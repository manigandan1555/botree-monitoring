package com.botree.agent.configsync;

import com.botree.agent.config.AgentProperties;
import com.botree.agent.config.TableNames;
import com.botree.agent.ingest.AdminIngestClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Independent heartbeat ticker — separate from ConfigSyncService so a transient
 * config-load failure doesn't stop liveness updates. Writes to both:
 *   - admin via HTTP (/api/internal/ingest/heartbeat)  — preferred
 *   - bt_server directly (fallback if admin unreachable or admin.base-url blank)
 *
 * {@link ServerRegistrar} still runs once at boot to upsert hostname / role.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartbeatScheduler {

    private final AgentProperties props;
    private final AdminIngestClient admin;
    private final TableNames t;
    private final @Qualifier("monitoringJdbc") NamedParameterJdbcTemplate jdbc;

    @Value("${admin.base-url:}") private String adminUrl;

    @Scheduled(fixedDelayString = "${agent.heartbeat-interval-ms:30000}")
    public void beat() {
        boolean sentToAdmin = false;
        if (adminUrl != null && !adminUrl.isBlank()) {
            try { admin.heartbeat(); sentToAdmin = true; }
            catch (Exception e) { log.debug("admin heartbeat failed: {}", e.getMessage()); }
        }
        if (!sentToAdmin) {
            try {
                jdbc.update(
                    "UPDATE " + t.server() + " SET last_heartbeat = NOW(), status = 'UP'" +
                    " WHERE agent_id = :a",
                    new MapSqlParameterSource("a", props.getAgentId()));
            } catch (Exception e) {
                log.warn("heartbeat direct-DB fallback failed: {}", e.getMessage());
            }
        }
    }
}
