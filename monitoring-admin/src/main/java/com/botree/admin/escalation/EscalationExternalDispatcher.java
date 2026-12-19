package com.botree.admin.escalation;

import com.botree.admin.entity.AlertChannelConfig;
import com.botree.admin.entity.AlertEvent;
import com.botree.admin.repository.AlertChannelConfigRepo;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Properties;

/**
 * External-channel dispatcher for escalation ladder members that are addressed
 * by raw contact details (externalEmail, teamsWebhook) rather than linked to an
 * {@code AppUser}. Reuses the SMTP config already stored for that client in
 * {@code bt_alert_channel_config} so SMTP creds remain centrally rotatable.
 *
 * SMS/externalPhone is left as a TODO — Twilio / SMS-gateway integration is
 * not wired in admin yet.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EscalationExternalDispatcher {

    private final AlertChannelConfigRepo channels;
    private final ObjectMapper mapper = new ObjectMapper();
    private final RestTemplate rest = new RestTemplate();

    /** Returns true on successful send. */
    public boolean sendEmail(Long clientId, String toEmail, AlertEvent e) {
        if (toEmail == null || toEmail.isBlank()) return false;
        Map<String, Object> smtp = loadSmtpConfig(clientId);
        if (smtp == null) {
            log.warn("escalation email skipped — no EMAIL channel config for client {}", clientId);
            return false;
        }
        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(str(smtp, "host"));
            sender.setPort(intVal(smtp, "port", 587));
            sender.setUsername(str(smtp, "username"));
            sender.setPassword(str(smtp, "password"));

            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", String.valueOf(boolVal(smtp, "starttls", true)));

            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, false, "UTF-8");
            String from = str(smtp, "from");
            if (from != null && !from.isBlank()) h.setFrom(from);
            h.setTo(toEmail);
            h.setSubject("[" + nn(e.getAlertType()) + "] " + nn(e.getTitle()));
            h.setText(buildEmailBody(e), false);
            sender.send(msg);
            return true;
        } catch (Exception ex) {
            log.warn("escalation email to {} failed: {}", toEmail, ex.getMessage());
            return false;
        }
    }

    /** Posts a minimal Teams MessageCard payload to the webhook URL. */
    public boolean sendTeamsWebhook(String webhookUrl, AlertEvent e) {
        if (webhookUrl == null || webhookUrl.isBlank()) return false;
        try {
            Map<String, Object> card = Map.of(
                    "@type",       "MessageCard",
                    "@context",    "http://schema.org/extensions",
                    "summary",     nn(e.getTitle()),
                    "themeColor",  "FF0000",
                    "title",       "[" + nn(e.getAlertType()) + "] " + nn(e.getTitle()),
                    "text",        nn(e.getMessage())
            );
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            rest.exchange(webhookUrl, org.springframework.http.HttpMethod.POST,
                    new HttpEntity<>(card, h), String.class);
            return true;
        } catch (Exception ex) {
            log.warn("escalation teams webhook failed: {}", ex.getMessage());
            return false;
        }
    }

    private Map<String, Object> loadSmtpConfig(Long clientId) {
        for (AlertChannelConfig c : channels.findByClientId(clientId)) {
            if (!"EMAIL".equalsIgnoreCase(c.getChannel()) || !c.isEnabled()) continue;
            try { return mapper.readValue(c.getConfigJson(), new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}); }
            catch (Exception e) { log.warn("parse EMAIL config_json failed: {}", e.getMessage()); }
        }
        return null;
    }

    private String buildEmailBody(AlertEvent e) {
        StringBuilder sb = new StringBuilder();
        sb.append(nn(e.getMessage())).append("\n\n");
        sb.append("Category: ").append(nn(e.getCategory())).append("\n");
        if (e.getServerName() != null) sb.append("Server:   ").append(e.getServerName()).append("\n");
        if (e.getServerRole() != null) sb.append("Role:     ").append(e.getServerRole()).append("\n");
        if (e.getModuleType() != null) sb.append("Module:   ").append(e.getModuleType()).append("\n");
        sb.append("When:     ").append(e.getCreatedAt()).append("\n");
        return sb.toString();
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k); return v == null ? null : v.toString();
    }
    private static int intVal(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? def : Integer.parseInt(v.toString()); }
        catch (Exception e) { return def; }
    }
    private static boolean boolVal(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k);
        if (v instanceof Boolean b) return b;
        return v == null ? def : Boolean.parseBoolean(v.toString());
    }
    private static String nn(String s) { return s == null ? "" : s; }
}
