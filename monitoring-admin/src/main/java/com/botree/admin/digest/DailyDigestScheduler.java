package com.botree.admin.digest;

import com.botree.admin.entity.AlertChannelConfig;
import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.AppUser;
import com.botree.admin.repository.AlertChannelConfigRepo;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.repository.UserClientAccessRepo;
import com.botree.admin.repository.UserProjectAccessRepo;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Sends each opted-in user a morning digest listing yesterday's alerts in the
 * clients / projects they have {@code can_view_alerts} access to.
 *
 * SMTP creds come from the first enabled EMAIL entry in
 * {@code bt_alert_channel_config} that matches any of the user's granted
 * clients. If the user has no granted client with email configured, the
 * digest is skipped for that user.
 *
 * Opt-in via {@code PATCH /api/v1/me/profile { "digestEnabled": true }}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DailyDigestScheduler {

    private final AppUserRepo users;
    private final UserClientAccessRepo clientAccess;
    private final UserProjectAccessRepo projectAccess;
    private final AlertEventRepo alerts;
    private final AlertChannelConfigRepo channels;
    private final ClientRepo clients;
    private final ProjectRepo projects;
    private final ObjectMapper mapper = new ObjectMapper();

    /** Default: 08:00 every day. Tune via digest.cron. */
    @Scheduled(cron = "${digest.cron:0 0 8 * * *}")
    public void run() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDateTime from  = LocalDateTime.of(yesterday, LocalTime.MIDNIGHT);
        LocalDateTime to    = from.plusDays(1);

        for (AppUser u : users.findAll()) {
            if (!u.isDigestEnabled()) continue;
            if (u.getDeletedAt() != null) continue;
            if (u.getEmail() == null || u.getEmail().isBlank()) continue;
            try { sendOne(u, from, to); }
            catch (Exception e) { log.warn("digest failed for user {}: {}", u.getId(), e.getMessage()); }
        }
    }

    private void sendOne(AppUser u, LocalDateTime from, LocalDateTime to) {
        // Resolve the user's visible clients + projects via the can_view_alerts grants.
        List<Long> clientIds = clientAccess.findByUserId(u.getId()).stream()
                .filter(a -> a.isCanViewAlerts()).map(a -> a.getClientId()).distinct().toList();
        List<Long> projectIds = projectAccess.findByUserId(u.getId()).stream()
                .filter(a -> a.isCanViewAlerts()).map(a -> a.getProjectId()).distinct().toList();
        if (clientIds.isEmpty() && projectIds.isEmpty()) return;

        // Fold project-only grants into the client dimension so the query filter works.
        Set<Long> allClientIds = new HashSet<>(clientIds);
        if (!projectIds.isEmpty()) {
            projects.findAllById(projectIds).forEach(p -> allClientIds.add(p.getClientId()));
        }
        if (allClientIds.isEmpty()) return;

        List<AlertEvent> rows = alerts.findFeed(
                new ArrayList<>(allClientIds),
                projectIds.isEmpty() ? null : projectIds,
                null, null, null, null, from, to,
                PageRequest.of(0, 500));
        if (rows.isEmpty()) return;

        Map<String, Object> smtp = pickSmtp(allClientIds);
        if (smtp == null) { log.debug("digest: no SMTP for user {}", u.getId()); return; }

        String body = buildBody(u, rows, from.toLocalDate());
        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(str(smtp, "host"));
            sender.setPort(intVal(smtp, "port", 587));
            sender.setUsername(str(smtp, "username"));
            sender.setPassword(str(smtp, "password"));
            Properties p = sender.getJavaMailProperties();
            p.put("mail.transport.protocol", "smtp");
            p.put("mail.smtp.auth", "true");
            p.put("mail.smtp.starttls.enable", String.valueOf(boolVal(smtp, "starttls", true)));

            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, false, "UTF-8");
            String fromAddr = str(smtp, "from");
            if (fromAddr != null && !fromAddr.isBlank()) h.setFrom(fromAddr);
            h.setTo(u.getEmail());
            h.setSubject("[Monitoring] Daily digest — " + from.toLocalDate() + " (" + rows.size() + " alert(s))");
            h.setText(body, false);
            sender.send(msg);
            log.info("digest sent: user={} alerts={}", u.getId(), rows.size());
        } catch (Exception e) {
            log.warn("digest email failed for user {}: {}", u.getId(), e.getMessage());
        }
    }

    private Map<String, Object> pickSmtp(Set<Long> clientIds) {
        for (Long cid : clientIds) {
            for (AlertChannelConfig c : channels.findByClientId(cid)) {
                if (!"EMAIL".equalsIgnoreCase(c.getChannel()) || !c.isEnabled()) continue;
                try { return mapper.readValue(c.getConfigJson(), new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}); }
                catch (Exception e) { /* try next */ }
            }
        }
        return null;
    }

    private String buildBody(AppUser u, List<AlertEvent> rows, LocalDate day) {
        long crit  = rows.stream().filter(r -> "CRITICAL".equalsIgnoreCase(r.getAlertType())).count();
        long warn  = rows.stream().filter(r -> "WARNING".equalsIgnoreCase(r.getAlertType())).count();
        long info  = rows.stream().filter(r -> "INFO".equalsIgnoreCase(r.getAlertType())).count();

        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(u.getFullName() == null ? u.getUsername() : u.getFullName()).append(",\n\n");
        sb.append("Here is your monitoring digest for ").append(day).append(":\n\n");
        sb.append("  Total:    ").append(rows.size()).append('\n');
        sb.append("  Critical: ").append(crit).append('\n');
        sb.append("  Warning:  ").append(warn).append('\n');
        sb.append("  Info:     ").append(info).append("\n\n");

        sb.append("Top alerts:\n");
        int shown = 0;
        for (AlertEvent r : rows) {
            if (shown++ >= 20) break;
            sb.append("  [").append(nn(r.getAlertType())).append("] ")
              .append(nn(r.getTitle()))
              .append("  (").append(r.getCreatedAt()).append(")\n");
        }
        if (rows.size() > 20) sb.append("  ... and ").append(rows.size() - 20).append(" more\n");
        sb.append("\nOpen the mobile app or admin dashboard for details.\n");
        sb.append("To stop receiving this email: PATCH /api/v1/me/profile { \"digestEnabled\": false }\n");
        return sb.toString();
    }

    private static String str(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? null : v.toString(); }
    private static int intVal(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? def : Integer.parseInt(v.toString()); } catch (Exception e) { return def; }
    }
    private static boolean boolVal(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k);
        if (v instanceof Boolean b) return b;
        return v == null ? def : Boolean.parseBoolean(v.toString());
    }
    private static String nn(String s) { return s == null ? "" : s; }
}
