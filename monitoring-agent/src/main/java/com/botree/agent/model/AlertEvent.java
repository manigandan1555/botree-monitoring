package com.botree.agent.model;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class AlertEvent {
    private Long clientId;
    private Long projectId;
    private Long serverId;
    private Long ruleId;
    private ModuleType module;
    private String category;
    private AlertType type;
    private String title;
    private String message;
    private Map<String, Object> payload;
    private String dedupKey;
    private String correlationKey;
    private String idempotencyKey;
    private String serverRole;
    private String serverName;
}
