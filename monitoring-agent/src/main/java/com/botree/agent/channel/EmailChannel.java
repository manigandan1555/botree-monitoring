package com.botree.agent.channel;

import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Sends email from the AGENT using SMTP details held centrally in
 * bt_alert_channel_config.config_json. No local Spring MailSender —
 * every send builds a Session from the admin-managed config, so credentials
 * can be rotated via the admin UI without touching the agent.
 *
 * Expected config_json shape:
 * <pre>
 * {
 *   "smtp": {
 *     "host": "smtp.office365.com", "port": 587,
 *     "auth": true, "starttls": true,
 *     "username": "noreply@botree.co.in", "password": "***"
 *   },
 *   "from": "noreply@botree.co.in",
 *   "to":   ["oncall@client.com"],
 *   "cc":   []
 * }
 * </pre>
 */
@Slf4j
@Component
public class EmailChannel implements NotificationChannel {

    @Override public String name() { return "EMAIL"; }

    @Override
    @SuppressWarnings("unchecked")
    public String send(AlertEvent event, AgentContext.ChannelConfig cfg) throws MessagingException {
        Map<String, Object> cj = cfg.getConfig();
        if (cj == null) throw new IllegalStateException("email config missing");
        Map<String, Object> smtp = (Map<String, Object>) cj.get("smtp");
        if (smtp == null) throw new IllegalStateException("email config missing 'smtp' block");

        String host = str(smtp, "host", null);
        int port    = intVal(smtp, "port", 587);
        boolean auth     = bool(smtp, "auth", true);
        boolean starttls = bool(smtp, "starttls", true);
        String user      = str(smtp, "username", null);
        String pass      = str(smtp, "password", null);

        String from = str(cj, "from", user);
        List<String> to = asList(cj.get("to"));
        List<String> cc = asList(cj.get("cc"));
        if (host == null || from == null || to.isEmpty())
            throw new IllegalStateException("email config needs smtp.host, from, to[]");

        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.auth", String.valueOf(auth));
        props.put("mail.smtp.starttls.enable", String.valueOf(starttls));
        if (starttls) props.put("mail.smtp.ssl.protocols", "TLSv1.2");

        Session session = auth
                ? Session.getInstance(props, new jakarta.mail.Authenticator() {
                    @Override protected jakarta.mail.PasswordAuthentication getPasswordAuthentication() {
                        return new jakarta.mail.PasswordAuthentication(user, pass);
                    }})
                : Session.getInstance(props);

        MimeMessage msg = new MimeMessage(session);
        msg.setFrom(new InternetAddress(from));
        for (String t : to) msg.addRecipient(Message.RecipientType.TO, new InternetAddress(t));
        for (String c : cc) msg.addRecipient(Message.RecipientType.CC, new InternetAddress(c));
        msg.setSubject("[" + event.getType() + "] " + nn(event.getTitle()));
        msg.setText(nn(event.getMessage()));

        Transport.send(msg);
        log.info("email sent to {} (cc {})", to, cc);
        return String.join(",", to);
    }

    private static String str(Map<String, Object> m, String k, String def) {
        Object v = m.get(k); return v == null ? def : v.toString();
    }
    private static int intVal(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v == null) return def;
        if (v instanceof Number n) return n.intValue();
        try { return Integer.parseInt(v.toString().trim()); }
        catch (NumberFormatException e) { return def; }
    }
    private static boolean bool(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k); return v == null ? def : Boolean.parseBoolean(v.toString());
    }
    @SuppressWarnings("unchecked")
    private static List<String> asList(Object v) {
        if (v instanceof List<?> l) return (List<String>) l;
        return List.of();
    }
    private static String nn(String s) { return s == null ? "" : s; }
}
