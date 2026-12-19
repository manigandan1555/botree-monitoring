package com.botree.agent.model;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class MetricSample {
    private Long clientId;
    private Long projectId;
    private Long serverId;
    private ModuleType module;
    private String name;
    private Double value;
    private Map<String, Object> tags;
}
