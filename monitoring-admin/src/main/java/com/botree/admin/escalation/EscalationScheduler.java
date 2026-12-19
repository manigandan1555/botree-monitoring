package com.botree.admin.escalation;

import com.botree.admin.entity.*;
import com.botree.admin.fcm.FcmService;
import com.botree.admin.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Per minute:
 *   for each OPEN alert whose rule has an escalation group:
 *     find the next escalation LEVEL whose delay has elapsed and that has
 *     not yet been notified; notify ALL members at that level in parallel
 *     (individual users + every user inside any user_group at that level).
 *
 * Quiet hours apply per member — a silenced member is skipped but the level
 * still advances, so one quiet member can't block the whole level.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EscalationScheduler {

    private final AlertEventRepo events;
    private final AlertRuleRepo rules;
    private final EscalationMemberRepo members;
    private final AlertDeliveryRepo deliveries;
    private final UserGroupMemberRepo groupMembers;
    private final FcmService fcm;
    private final EscalationExternalDispatcher external;
    private final com.botree.admin.repository.MaintenanceWindowRepo maintenanceWindows;

    @Scheduled(fixedDelayString = "${escalation.scheduler.interval-ms:60000}")
    public void run() {
        for (AlertEvent e : events.findByStatus("OPEN")) {
            if (e.getRuleId() == null) continue;
            try { escalateOne(e); }
            catch (Exception ex) { log.warn("escalation failed for alert {}: {}", e.getId(), ex.getMessage()); }
        }
    }

    private void escalateOne(AlertEvent e) {
        // During a maintenance window, the alert still sits in OPEN state but
        // nobody gets paged. When the window ends, the next scheduler tick
        // picks up where it left off.
        if (!maintenanceWindows.findActiveMatching(
                e.getClientId(), e.getProjectId(), e.getServerId(),
                e.getModuleType(), LocalDateTime.now()).isEmpty()) {
            log.debug("escalation suppressed for alert {} (maintenance window)", e.getId());
            return;
        }

        AlertRule rule = rules.findById(e.getRuleId()).orElse(null);
        if (rule == null || rule.getEscalationGroupId() == null) return;

        List<EscalationMember> ladder = members.findByGroupIdOrderByLevelAsc(rule.getEscalationGroupId());
        if (ladder.isEmpty()) return;

        // Group ladder members by level
        Map<Integer, List<EscalationMember>> byLevel = ladder.stream()
                .collect(Collectors.groupingBy(EscalationMember::getLevel, TreeMap::new, Collectors.toList()));

        int highestSent = deliveries.findByAlertEventId(e.getId()).stream()
                .map(d -> d.getEscalationLevel() == null ? 0 : d.getEscalationLevel())
                .max(Integer::compareTo).orElse(0);

        for (Map.Entry<Integer, List<EscalationMember>> entry : byLevel.entrySet()) {
            int level = entry.getKey();
            if (level <= highestSent) continue;

            int delay = entry.getValue().stream().mapToInt(EscalationMember::getDelayMinutes).min().orElse(0);
            long mins = Duration.between(e.getCreatedAt() == null ? LocalDateTime.now() : e.getCreatedAt(),
                                          LocalDateTime.now()).toMinutes();
            if (mins < delay) return; // not yet time

            notifyAllAtLevel(e, entry.getValue());
            return; // one level per tick
        }
    }

    private void notifyAllAtLevel(AlertEvent e, List<EscalationMember> levelMembers) {
        if (levelMembers == null || levelMembers.isEmpty()) return;
        // Expand user groups to individual users; de-dup; drop quiet-hour ones.
        Set<Long> userTargets = new HashSet<>();
        List<String> emailTargets = new ArrayList<>();
        List<String> teamsTargets = new ArrayList<>();
        int skippedSms = 0;

        for (EscalationMember m : levelMembers) {
            if (inQuietHours(m)) continue;
            if (m.getUserId() != null) userTargets.add(m.getUserId());
            if (m.getUserGroupId() != null) {
                groupMembers.findByGroupId(m.getUserGroupId())
                        .forEach(gm -> userTargets.add(gm.getUserId()));
            }
            if (m.getExternalEmail()  != null && !m.getExternalEmail().isBlank()) emailTargets.add(m.getExternalEmail());
            if (m.getTeamsWebhook()   != null && !m.getTeamsWebhook().isBlank())  teamsTargets.add(m.getTeamsWebhook());
            if (m.getExternalPhone()  != null && !m.getExternalPhone().isBlank()) skippedSms++;
        }

        int level = levelMembers.get(0).getLevel();

        for (Long uid : userTargets) {
            fcm.dispatchForUser(uid, e.getTitle(), e.getMessage(),
                    Map.of("alertId", String.valueOf(e.getId()),
                           "type", e.getAlertType() == null ? "" : e.getAlertType(),
                           "level", String.valueOf(level)));
            recordDelivery(e.getId(), "FCM", "user:" + uid, level, "SENT");
        }
        for (String email : emailTargets) {
            boolean ok = external.sendEmail(e.getClientId(), email, e);
            recordDelivery(e.getId(), "EMAIL", "email:" + email, level, ok ? "SENT" : "FAILED");
        }
        for (String url : teamsTargets) {
            boolean ok = external.sendTeamsWebhook(url, e);
            recordDelivery(e.getId(), "TEAMS", "webhook", level, ok ? "SENT" : "FAILED");
        }
        if (skippedSms > 0) {
            log.info("escalation: skipped {} SMS target(s) — SMS dispatcher not wired", skippedSms);
            // TODO: wire Twilio / SMS-gateway integration
        }

        log.info("escalation level {} fan-out for alert {}: fcm={}, email={}, teams={}, sms-skipped={}",
                level, e.getId(), userTargets.size(), emailTargets.size(), teamsTargets.size(), skippedSms);
    }

    private boolean inQuietHours(EscalationMember m) {
        if (m.getQuietHoursStart() == null || m.getQuietHoursEnd() == null) return false;
        String tz = m.getTimezone() == null ? "Asia/Kolkata" : m.getTimezone();
        LocalTime now = LocalTime.now(ZoneId.of(tz));
        LocalTime s = m.getQuietHoursStart();
        LocalTime e = m.getQuietHoursEnd();
        return s.isBefore(e) ? (!now.isBefore(s) && now.isBefore(e))
                             : (!now.isBefore(s) || now.isBefore(e));
    }

    private void recordDelivery(Long alertId, String channel, String recipient, int level, String status) {
        deliveries.save(AlertDelivery.builder()
                .alertEventId(alertId).channel(channel).recipient(recipient)
                .status(status).escalationLevel(level)
                .idempotencyKey(UUID.randomUUID().toString()).build());
    }
}
