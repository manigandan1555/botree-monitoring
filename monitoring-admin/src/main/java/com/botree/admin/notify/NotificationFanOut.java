package com.botree.admin.notify;

import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.AlertSnooze;
import com.botree.admin.entity.NotificationSubscription;
import com.botree.admin.fcm.FcmService;
import com.botree.admin.repository.AlertSnoozeRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.MaintenanceWindowRepo;
import com.botree.admin.repository.NotificationSubscriptionRepo;
import com.botree.admin.repository.UserClientAccessRepo;
import com.botree.admin.repository.UserProjectAccessRepo;
import com.botree.admin.stream.RealtimeHub;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;

/**
 * At alert ingest, fans the alert out to every user whose subscription matches.
 * This is independent of the escalation ladder — think of it as the
 * "copy me on anything that looks like X" layer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationFanOut {

    private final NotificationSubscriptionRepo subs;
    private final AppUserRepo users;
    private final FcmService fcm;
    private final UserClientAccessRepo clientAccess;
    private final UserProjectAccessRepo projectAccess;
    private final AlertSnoozeRepo snoozes;
    private final MaintenanceWindowRepo maintenanceWindows;
    private final RealtimeHub realtime;
    // Email/Teams delivery hooks can be added by injecting the agent-side channels
    // into admin once they're wired here; keeping FCM as the mandatory one for now.

    @Async
    public void send(AlertEvent e) {
        try {
            // Hard suppression: if the client (optionally narrowed to project /
            // server / module) is in a maintenance window right now, skip the
            // entire fan-out. The alert still exists in the feed; it just
            // doesn't wake anyone up.
            if (!maintenanceWindows.findActiveMatching(
                    e.getClientId(), e.getProjectId(), e.getServerId(),
                    e.getModuleType(), LocalDateTime.now()).isEmpty()) {
                log.debug("alert {} suppressed by maintenance window", e.getId());
                return;
            }

            List<NotificationSubscription> matches = subs.findMatching(
                    e.getClientId(), e.getProjectId(), e.getServerId(),
                    e.getServerRole(), e.getModuleType(),
                    e.getCategory(), e.getAlertType());

            Map<Long, Set<String>> perUserChannels = new HashMap<>();
            for (NotificationSubscription s : matches) {
                if (inQuietHours(s)) continue;
                perUserChannels
                        .computeIfAbsent(s.getUserId(), k -> new HashSet<>())
                        .addAll(parseChannels(s.getChannels()));
            }

            // (1) explicit subscription-based pushes (quiet-hours + snooze aware)
            Set<Long> subscribed = new HashSet<>();
            LocalDateTime now = LocalDateTime.now();
            for (var entry : perUserChannels.entrySet()) {
                Long uid = entry.getKey();
                if (users.findById(uid).isEmpty()) continue;
                if (isSnoozed(uid, e, now)) continue;
                if (entry.getValue().contains("FCM")) {
                    fcm.dispatchForUser(uid, e.getTitle(), e.getMessage(),
                            Map.of("alertId", String.valueOf(e.getId()),
                                   "type",    nn(e.getAlertType()),
                                   "source",  "subscription"));
                    subscribed.add(uid);
                }
            }

            // (2) access-based pushes — every user with can_view_alerts for the
            //     alert's client or project gets the push automatically, minus
            //     anyone we already pushed via subscription. This is how
            //     "employees mapped to the project" get notified without
            //     requiring an explicit subscription row.
            Set<Long> accessUsers = new HashSet<>();
            if (e.getClientId()  != null) accessUsers.addAll(clientAccess.findAlertViewerUserIdsByClient(e.getClientId()));
            if (e.getProjectId() != null) accessUsers.addAll(projectAccess.findAlertViewerUserIdsByProject(e.getProjectId()));
            accessUsers.removeAll(subscribed);
            for (Long uid : accessUsers) {
                if (users.findById(uid).isEmpty()) continue;
                if (isSnoozed(uid, e, now)) continue;
                fcm.dispatchForUser(uid, e.getTitle(), e.getMessage(),
                        Map.of("alertId", String.valueOf(e.getId()),
                               "type",    nn(e.getAlertType()),
                               "source",  "access"));
            }

            int total = subscribed.size() + accessUsers.size();
            if (total == 0) log.debug("alert {} matched no subscribers or access viewers", e.getId());
            else log.info("fan-out(FCM): alert {} -> {} user(s) ({} sub + {} access)",
                    e.getId(), total, subscribed.size(), accessUsers.size());

            // Realtime SSE for foregrounded clients — same recipient set as FCM
            // so an in-app Flutter screen gets an instant update while a
            // backgrounded app still relies on the push notification.
            Set<Long> targets = new HashSet<>(subscribed);
            targets.addAll(accessUsers);
            if (!targets.isEmpty()) {
                realtime.publishToUsers(targets, "alert.new", Map.of(
                        "alertId",   e.getId(),
                        "clientId",  e.getClientId(),
                        "projectId", e.getProjectId(),
                        "title",     nn(e.getTitle()),
                        "alertType", nn(e.getAlertType()),
                        "status",    nn(e.getStatus())));
            }
        } catch (Exception ex) {
            log.warn("fan-out failed for alert {}: {}", e.getId(), ex.getMessage());
        }
    }

    /**
     * True if this user has an active snooze that matches the alert. A snooze
     * with all scope fields null is a catch-all mute; otherwise the single
     * scope field must match the alert on the named dimension.
     */
    private boolean isSnoozed(Long userId, AlertEvent e, LocalDateTime now) {
        for (AlertSnooze s : snoozes.findActive(userId, now)) {
            String t = s.getScopeType();
            String v = s.getScopeValue();
            if (t == null) return true; // catch-all
            boolean match = switch (t) {
                case "MODULE"     -> v != null && v.equalsIgnoreCase(nn(e.getModuleType()));
                case "CATEGORY"   -> v != null && v.equalsIgnoreCase(nn(e.getCategory()));
                case "ALERT_TYPE" -> v != null && v.equalsIgnoreCase(nn(e.getAlertType()));
                case "CLIENT"     -> v != null && v.equals(String.valueOf(e.getClientId()));
                case "PROJECT"    -> v != null && v.equals(String.valueOf(e.getProjectId()));
                default           -> false;
            };
            if (match) return true;
        }
        return false;
    }

    /**
     * SSE-only fan-out for repeat occurrences of an already-OPEN alert. No FCM,
     * no email, no escalation tick — only live clients looking at the dashboard
     * see the occurrence counter tick. The point is to avoid paging the on-call
     * for the same problem twice.
     */
    public void notifyRepeat(AlertEvent e) {
        java.util.Set<Long> targets = new java.util.HashSet<>();
        if (e.getClientId()  != null) targets.addAll(clientAccess.findAlertViewerUserIdsByClient(e.getClientId()));
        if (e.getProjectId() != null) targets.addAll(projectAccess.findAlertViewerUserIdsByProject(e.getProjectId()));
        if (targets.isEmpty()) return;
        realtime.publishToUsers(targets, "alert.repeated", java.util.Map.of(
                "alertId",         e.getId(),
                "occurrenceCount", e.getOccurrenceCount(),
                "lastOccurredAt",  e.getLastOccurredAt() == null ? "" : e.getLastOccurredAt().toString()));
    }

    private boolean inQuietHours(NotificationSubscription s) {
        if (s.getQuietHoursStart() == null || s.getQuietHoursEnd() == null) return false;
        String tz = s.getTimezone() == null ? "Asia/Kolkata" : s.getTimezone();
        LocalTime now = LocalTime.now(ZoneId.of(tz));
        LocalTime start = s.getQuietHoursStart(), end = s.getQuietHoursEnd();
        return start.isBefore(end) ? (!now.isBefore(start) && now.isBefore(end))
                                   : (!now.isBefore(start) || now.isBefore(end));
    }

    private Set<String> parseChannels(String csv) {
        if (csv == null || csv.isBlank()) return Set.of();
        Set<String> out = new HashSet<>();
        for (String t : csv.split(",")) {
            String u = t.trim().toUpperCase(Locale.ROOT);
            if (!u.isEmpty()) out.add(u);
        }
        return out;
    }

    private String nn(String s) { return s == null ? "" : s; }
}
