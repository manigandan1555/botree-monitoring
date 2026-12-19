package com.botree.agent.channel;

import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;
import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Sends WhatsApp via Twilio from the AGENT. All credentials + destination
 * numbers come from bt_alert_channel_config.config_json (admin-managed).
 *
 * Expected config_json shape:
 * <pre>
 * {
 *   "accountSid": "AC...",
 *   "authToken":  "***",
 *   "from":       "whatsapp:+14155238886",
 *   "to":         ["whatsapp:+919000000001"]
 * }
 * </pre>
 */
@Slf4j
@Component
public class WhatsAppChannel implements NotificationChannel {

    @Override public String name() { return "WHATSAPP"; }

    @Override
    @SuppressWarnings("unchecked")
    public String send(AlertEvent event, AgentContext.ChannelConfig cfg) {
        Map<String, Object> cj = cfg.getConfig();
        if (cj == null) throw new IllegalStateException("whatsapp config missing");
        String sid  = str(cj, "accountSid");
        String tok  = str(cj, "authToken");
        String from = str(cj, "from");
        List<String> to = cj.get("to") instanceof List<?> l ? (List<String>) l : List.of();
        if (sid == null || tok == null || from == null || to.isEmpty()) {
            throw new IllegalStateException("whatsapp config needs accountSid, authToken, from, to[]");
        }

        Twilio.init(sid, tok);
        String body = "[" + event.getType() + "] " + nn(event.getTitle())
                + "\n" + nn(event.getMessage());

        int ok = 0;
        for (String number : to) {
            try {
                Message.creator(new PhoneNumber(number), new PhoneNumber(from), body).create();
                ok++;
            } catch (Exception e) {
                log.warn("whatsapp send to {} failed: {}", number, e.getMessage());
            }
        }
        return "whatsapp:" + ok + "/" + to.size();
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k); return v == null ? null : v.toString();
    }
    private static String nn(String s) { return s == null ? "" : s; }
}
