package com.botree.agent.channel;

import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Slf4j
@Component
public class TeamsChannel implements NotificationChannel {
    private final RestTemplate rest = new RestTemplate();

    @Override public String name() { return "TEAMS"; }

    @Override
    public String send(AlertEvent event, AgentContext.ChannelConfig cfg) {
        Map<String, Object> config = cfg.getConfig();
        String webhook = config == null ? null : (String) config.get("webhookUrl");
        if (webhook == null) throw new IllegalStateException("teams webhookUrl missing");

        String typeName = event.getType() == null ? "INFO" : event.getType().name();
        Map<String, Object> card = Map.of(
                "@type", "MessageCard",
                "themeColor", color(typeName),
                "title", event.getTitle() == null ? "" : event.getTitle(),
                "text", event.getMessage() == null ? "" : event.getMessage()
        );
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        rest.exchange(webhook, HttpMethod.POST, new HttpEntity<>(card, h), String.class);
        return webhook;
    }

    private String color(String type) {
        return switch (type) {
            case "CRITICAL" -> "FF0000";
            case "WARNING"  -> "FFA500";
            default          -> "0078D7";
        };
    }
}
