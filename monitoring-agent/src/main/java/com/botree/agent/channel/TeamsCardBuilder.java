package com.botree.agent.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Teams MessageCard JSON builder for agent alerts. */
@Component
public class TeamsCardBuilder {

    public static String getColorForEvent(String event) {
        return switch (event.toLowerCase()) {
            case "success" -> "#36a64f";
            case "warning" -> "#ffa500";
            case "long execution" -> "#1e90ff";
            case "failed" -> "#ff0000";
            default -> "#808080";
        };
    }

    public String buildMessageCard(String type, String env, String summary,
                                   String activityTitle, String activitySubtitle, String text) {
        return """
                {
                  "type": "MessageCard",
                  "context": "https://schema.org/extensions",
                  "themeColor": "622569",
                  "summary": "%s",
                  "sections": [
                  { "activityTitle": "%s",
                  "activitySubtitle": "%s",
                  "activityImage": "https://maricodashboard.botreesoftware.com/favicon.ico",
                  "text":"%s"
                  }
                  ]
                }
                """.formatted(summary, activityTitle, activitySubtitle, text);
    }

    /** Generic fact-list card used by DB processlist / monitor alerts. */
    public String buildFactCard(String type, String title, Map<String, String> facts) {
        String icon = switch (type) {
            case "Failed" -> "❌";
            case "Error" -> "🔥";
            case "LONG EXECUTION" -> "⏳";
            default -> "⚠️";
        };
        String themeColor = switch (type) {
            case "Error", "Failed" -> "FF0000";
            case "LONG EXECUTION" -> "FFA500";
            default -> "FFFF00";
        };

        Map<String, Object> card = new LinkedHashMap<>();
        card.put("@type", "MessageCard");
        card.put("@context", "http://schema.org/extensions");
        card.put("summary", title);
        card.put("themeColor", themeColor);
        card.put("title", icon + " " + title);

        List<Map<String, Object>> sections = new ArrayList<>();
        Map<String, Object> section = new LinkedHashMap<>();
        List<Map<String, String>> factList = new ArrayList<>();
        facts.forEach((k, v) -> factList.add(fact(k, v)));
        section.put("facts", factList);
        section.put("markdown", true);
        sections.add(section);
        card.put("sections", sections);

        try {
            return new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValueAsString(card);
        } catch (Exception e) {
            return "";
        }
    }

    private Map<String, String> fact(String name, String value) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("value", value);
        return f;
    }
}
