package com.botree.agent.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Port health probes. Each entry is a TCP endpoint to check (name, host, port,
 * timeout) plus an optional log file whose tail is attached when the check
 * fails. Typically used for client-deployed Java apps like Haleon SFA on
 * ports 9001 / 9002 / 9003.
 *
 * Example:
 * <pre>
 * monitor:
 *   ports:
 *     enabled: true
 *     cron: "0/30 * * * * *"
 *     connect-timeout-ms: 2000
 *     log-tail-bytes: 65536   # 64 KB of log appended on failure
 *     checks:
 *       - name: "SFA app"
 *         host: "localhost"
 *         port: 9001
 *         module: SFA
 *         logFile: /var/log/sfa/app.log
 * </pre>
 */
@Component
@ConfigurationProperties(prefix = "monitor.ports")
@Getter @Setter
public class PortCheckProperties {

    /** Master switch; defaults to false so existing deployments are not surprised. */
    private boolean enabled = false;

    /** Cron for the scheduled probe. Ignored unless {@link #enabled}. */
    private String cron = "0/30 * * * * *";

    /** TCP connect timeout per check. */
    private int connectTimeoutMs = 2000;

    /** Last N bytes of the log attached on failure. Tuned for a readable tail. */
    private int logTailBytes = 65_536;

    /** List of endpoints to probe. */
    private List<Check> checks = new ArrayList<>();

    @Getter @Setter
    public static class Check {
        /** Human label, e.g. "SFA app". Used in the alert title. */
        private String name;
        /** Host to connect to. Usually localhost since the agent runs on the box. */
        private String host = "localhost";
        /** TCP port to probe. */
        private int port;
        /** Module tag — SFA / DMS / RNA. Used for rule matching + routing. */
        private String module;
        /** Optional path to the app's log file. If set, the failing probe attaches its tail. */
        private String logFile;
    }
}
