package com.botree.agent.configsync;

import com.botree.agent.model.ModuleType;
import lombok.Data;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory view of this agent's resolved config: which client/project/server it runs under,
 * which modules are enabled, channel configs, and alert rules. Refreshed by {@link ConfigSyncService}.
 */
@Data
public class AgentContext {
    private volatile Long clientId;
    private volatile Long projectId;
    private volatile Long serverId;
    private volatile Set<ModuleType> enabledModules = Set.of();
    private final Map<String, ChannelConfig> channels = new ConcurrentHashMap<>();
    private volatile List<AlertRule> rules = List.of();

    public boolean isModuleEnabled(ModuleType m) { return enabledModules.contains(m); }

    @Data
    public static class ChannelConfig {
        private String channel;        // TEAMS | EMAIL | FCM | WHATSAPP
        private boolean enabled;
        private Map<String, Object> config;
    }

    @Data
    public static class AlertRule {
        private Long id;
        private ModuleType module;
        private String serverRole;     // NULL = any role
        private String category;
        private String alertType;      // CRITICAL | WARNING | INFO
        private boolean enabled;
        private List<String> channels; // TEAMS,EMAIL,FCM
        private Long escalationGroupId;
        private Map<String, Object> thresholds;
    }
}
