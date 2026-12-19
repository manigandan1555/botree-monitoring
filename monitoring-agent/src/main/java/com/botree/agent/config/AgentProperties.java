package com.botree.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Identifies this agent instance and the client/project/server it monitors.
 * Values come from application.yml on the host where the agent runs.
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {
    private String agentId;         // unique per agent process
    private String clientCode;      // e.g. ZYDUS
    private String projectCode;     // e.g. ZYDUS_HEALTHCARE
    private String hostname;
    private String environment;     // DEV | QA | UAT | PROD
    /** DB_MASTER | DB_SLAVE | SFA_DB | DMS_DB | RNA_DB | APP | SFA_APP | DMS_APP | RNA_APP | INTEGRATION | OTHER */
    private String serverRole = "OTHER";
    /** Which module this host belongs to, when applicable (SFA | DMS | RNA). */
    private String moduleType;
    private List<String> modules;   // modules this host can probe (hint; DB flag wins)
    private int configRefreshSeconds = 60;
}
