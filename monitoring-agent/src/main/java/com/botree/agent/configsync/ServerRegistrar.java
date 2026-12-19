package com.botree.agent.configsync;

import com.botree.agent.config.AgentProperties;
import com.botree.agent.config.TableNames;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Upserts this agent's row in bt_server at bootstrap. Idempotent on agent_id.
 * Admin pre-creates the server row to set agent_secret_hash + project; this
 * only updates hostname/ip/environment + marks UP.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ServerRegistrar {

    private final AgentProperties props;
    private final TableNames t;
    private final @Qualifier("monitoringJdbc") NamedParameterJdbcTemplate jdbc;

    @PostConstruct
    public void register() {
        try {
            int updated = jdbc.update(
                "UPDATE " + t.server() + " SET hostname = :h, environment = :e," +
                " server_role = COALESCE(server_role, :r), module_type = COALESCE(module_type, :m)," +
                " status = 'UP', last_heartbeat = NOW() WHERE agent_id = :a",
                new MapSqlParameterSource()
                    .addValue("h", props.getHostname())
                    .addValue("e", props.getEnvironment())
                    .addValue("r", props.getServerRole())
                    .addValue("m", props.getModuleType())
                    .addValue("a", props.getAgentId()));
            if (updated == 0) {
                log.warn("agent '{}' not pre-provisioned in {}. " +
                         "Create a bt_server row via /api/v1/servers to receive config.",
                         props.getAgentId(), t.server());
            }
        } catch (Exception e) {
            log.warn("self-registration failed: {}", e.getMessage());
        }
    }
}
