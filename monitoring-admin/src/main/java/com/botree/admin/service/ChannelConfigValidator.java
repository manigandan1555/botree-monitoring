package com.botree.admin.service;

import com.botree.admin.entity.AlertChannelConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * Validates that a channel's config_json carries the fields the agent will need.
 * Called by {@code AlertConfigController} before persist — fail-fast so operators
 * notice a broken webhook at save-time, not when the next alert can't be delivered.
 */
@Component
public class ChannelConfigValidator {

    private final ObjectMapper mapper = new ObjectMapper();

    public void validate(AlertChannelConfig c) {
        if (c.getChannel() == null) fail("channel is required");
        if (c.getConfigJson() == null || c.getConfigJson().isBlank())
            fail("config_json is required");

        JsonNode j;
        try { j = mapper.readTree(c.getConfigJson()); }
        catch (Exception e) { fail("config_json is not valid JSON: " + e.getMessage()); return; }

        switch (c.getChannel().toUpperCase()) {
            case "TEAMS"    -> requireText(j, "webhookUrl");
            case "EMAIL"    -> {
                JsonNode smtp = j.get("smtp");
                if (smtp == null || !smtp.isObject()) fail("EMAIL: config_json.smtp object is required");
                requireText(smtp, "host");
                requireArrayOrText(j, "from");
                if (!j.has("to") || !j.get("to").isArray() || j.get("to").size() == 0)
                    fail("EMAIL: config_json.to must be a non-empty array");
            }
            case "WHATSAPP" -> {
                requireText(j, "accountSid");
                requireText(j, "authToken");
                requireText(j, "from");
                if (!j.has("to") || !j.get("to").isArray() || j.get("to").size() == 0)
                    fail("WHATSAPP: config_json.to must be a non-empty array");
            }
            case "FCM"      -> fail("FCM is admin-managed; do not add a bt_alert_channel_config row for it");
            default         -> fail("unknown channel: " + c.getChannel());
        }
    }

    private void requireText(JsonNode n, String k) {
        if (n == null || !n.has(k) || n.get(k).asText("").isBlank())
            fail("field '" + k + "' is required");
    }
    private void requireArrayOrText(JsonNode n, String k) {
        if (n == null || !n.has(k)) fail("field '" + k + "' is required");
    }
    private void fail(String msg) { throw new IllegalArgumentException("invalid channel config: " + msg); }
}
