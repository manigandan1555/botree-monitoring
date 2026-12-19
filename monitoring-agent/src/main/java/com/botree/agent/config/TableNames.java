package com.botree.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Centralised table names. All DB access in the agent builds SQL off these so
 * the prefix (default {@code bt_}) can be switched entirely from properties.
 *
 * Override in application.yml:
 * <pre>
 * monitoring:
 *   tables:
 *     prefix: bt_
 *     # or per-table overrides:
 *     client: bt_client
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "monitoring.tables")
public class TableNames {
    private String prefix = "bt_";
    private String client;
    private String project;
    private String appModule;
    private String server;
    private String alertChannelConfig;
    private String alertRule;
    private String metricSample;
    private String usageStat;
    private String alertEvent;
    private String alertDelivery;

    public String client()             { return or(client,             "client"); }
    public String project()            { return or(project,            "project"); }
    public String appModule()          { return or(appModule,          "app_module"); }
    public String server()             { return or(server,             "server"); }
    public String alertChannelConfig() { return or(alertChannelConfig, "alert_channel_config"); }
    public String alertRule()          { return or(alertRule,          "alert_rule"); }
    public String metricSample()       { return or(metricSample,       "metric_sample"); }
    public String usageStat()          { return or(usageStat,          "usage_stat"); }
    public String alertEvent()         { return or(alertEvent,         "alert_event"); }
    public String alertDelivery()      { return or(alertDelivery,      "alert_delivery"); }

    private String or(String override, String suffix) {
        return override != null && !override.isBlank() ? override : prefix + suffix;
    }
}
