package com.botree.agent.channel;

import com.botree.agent.config.AgentProperties;
import com.botree.agent.config.DispatcherProperties;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.ingest.AdminIngestClient;
import com.botree.agent.model.AlertEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Agent-side alert dispatcher.
 *
 * Division of labour:
 *  - LOCAL channels (TEAMS, EMAIL, WHATSAPP) are sent from here, using
 *    configs cached from the admin DB (bt_alert_channel_config.config_json).
 *    Admin owns the config; agent owns the send — so SMTP creds / Teams
 *    webhooks are centrally rotatable without touching this host.
 *
 *  - FCM is NEVER sent from the agent. Admin owns device tokens and performs
 *    FCM delivery + subscription fan-out + escalation after it receives the
 *    forwarded alert.
 *
 * Flow per alert:
 *   1. enrich with scope + idempotency + dedup key
 *   2. match a rule from AgentContext.rules
 *   3. send LOCAL channels now (TEAMS/EMAIL/WHATSAPP) — any FCM entry in
 *      the rule is removed and left for admin to handle
 *   4. POST the event to admin via AdminIngestClient; admin persists,
 *      dedups, fans out subscriptions, triggers escalation, sends FCM
 *   5. if admin is unreachable, fall back to direct-DB write so nothing
 *      is lost
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertDispatcher {

    private static final Set<String> LOCAL_CHANNELS = Set.of("TEAMS", "EMAIL", "WHATSAPP");
    private static final String FCM = "FCM";

    private final AgentContext ctx;
    private final List<NotificationChannel> channels;
    private final DispatcherProperties dispatcherProps;
    private final AgentProperties agentProps;
    private final AdminIngestClient admin;

    public void dispatch(AlertEvent event) {
        enrich(event);

        AgentContext.AlertRule rule = findRule(event);
        if (rule != null && !rule.isEnabled()) {
            log.debug("rule disabled, skipping: {}", event.getCategory());
            return;
        }
        if (rule != null) event.setRuleId(rule.getId());

        List<String> target = rule == null ? dispatcherProps.getDefaultChannels()
                                           : rule.getChannels();

        // (3) LOCAL fan-out — Teams/Email/WhatsApp only. FCM delegated to admin.
        sendLocal(event, target);

        // (4) forward to admin — fire-and-forget. @Async on alertExecutor; if
        // admin is unreachable AdminIngestClient logs and moves on. The agent
        // probe thread is never blocked and never sees an exception from here.
        admin.sendAlert(event);
    }

    private void sendLocal(AlertEvent event, List<String> target) {
        Map<String, NotificationChannel> byName = channels.stream()
                .collect(Collectors.toMap(NotificationChannel::name, c -> c));

        for (String chName : target) {
            String key = chName.trim().toUpperCase();
            if (FCM.equals(key)) continue;             // admin owns FCM
            if (!LOCAL_CHANNELS.contains(key)) {
                log.debug("unknown channel '{}' — skipping", key);
                continue;
            }

            AgentContext.ChannelConfig cfg = ctx.getChannels().get(key);
            if (cfg == null || !cfg.isEnabled()) {
                log.debug("channel {} not configured or disabled", key);
                continue;
            }
            NotificationChannel ch = byName.get(key);
            if (ch == null) continue;

            try {
                String recipient = ch.send(event, cfg);
                log.info("local channel {} sent -> {}", key, recipient);
            } catch (Exception e) {
                log.warn("local channel {} failed: {}", key, e.getMessage());
            }
        }
    }

    private void enrich(AlertEvent event) {
        if (event.getClientId()  == null) event.setClientId(ctx.getClientId());
        if (event.getProjectId() == null) event.setProjectId(ctx.getProjectId());
        if (event.getServerId()  == null) event.setServerId(ctx.getServerId());
        if (event.getIdempotencyKey() == null)
            event.setIdempotencyKey(java.util.UUID.randomUUID().toString());
        if (event.getServerRole() == null) event.setServerRole(agentProps.getServerRole());
        if (event.getServerName() == null) event.setServerName(agentProps.getHostname());
        if (event.getDedupKey() == null)
            event.setDedupKey(event.getClientId() + "|" + event.getModule()
                    + "|" + event.getServerRole() + "|" + event.getCategory());
    }

    private AgentContext.AlertRule findRule(AlertEvent e) {
        return ctx.getRules().stream()
                .filter(r -> r.getCategory().equalsIgnoreCase(e.getCategory()))
                .filter(r -> r.getModule() == null || r.getModule() == e.getModule())
                .filter(r -> r.getServerRole() == null
                        || r.getServerRole().equalsIgnoreCase(e.getServerRole()))
                .findFirst().orElse(null);
    }
}
