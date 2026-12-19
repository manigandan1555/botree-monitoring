package com.botree.agent.configsync;

import com.botree.agent.config.AgentProperties;
import com.botree.agent.config.TableNames;
import com.botree.agent.model.ModuleType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/** Resolves and refreshes this agent's config from the monitoring DB. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigSyncService {

    private final AgentProperties props;
    private final TableNames t;
    private final @Qualifier("monitoringJdbc") NamedParameterJdbcTemplate jdbc;
    private final AgentContext context;
    private final ObjectMapper mapper = new ObjectMapper();

    @PostConstruct
    public void bootstrap() { refresh(); }

    @Scheduled(fixedDelayString = "#{${agent.config-refresh-seconds:60} * 1000}")
    public void refresh() {
        try {
            resolveClientProject();
            loadModules();
            loadChannels();
            loadRules();
            // heartbeat is handled by HeartbeatScheduler on its own cadence
        } catch (Exception e) {
            log.warn("config refresh failed: {}", e.getMessage());
        }
    }

    private void resolveClientProject() {
        Long clientId = jdbc.queryForObject(
                "SELECT id FROM " + t.client() + " WHERE code = :c",
                Map.of("c", props.getClientCode()), Long.class);
        Long projectId = jdbc.queryForObject(
                "SELECT id FROM " + t.project() + " WHERE client_id = :c AND code = :p",
                Map.of("c", clientId, "p", props.getProjectCode()), Long.class);
        context.setClientId(clientId);
        context.setProjectId(projectId);
    }

    private void loadModules() {
        List<String> enabled = jdbc.queryForList(
                "SELECT module_type FROM " + t.appModule() +
                " WHERE project_id = :p AND enabled = 1",
                Map.of("p", context.getProjectId()), String.class);
        context.setEnabledModules(enabled.stream()
                .map(ModuleType::valueOf).collect(Collectors.toUnmodifiableSet()));
    }

    private void loadChannels() {
        context.getChannels().clear();
        jdbc.query(
                "SELECT channel, enabled, config_json FROM " + t.alertChannelConfig() +
                " WHERE client_id = :c",
                Map.of("c", context.getClientId()), rs -> {
            var cc = new AgentContext.ChannelConfig();
            cc.setChannel(rs.getString("channel"));
            cc.setEnabled(rs.getBoolean("enabled"));
            cc.setConfig(readJson(rs.getString("config_json")));
            context.getChannels().put(cc.getChannel(), cc);
        });
    }

    private void loadRules() {
        List<AgentContext.AlertRule> rules = jdbc.query(
                "SELECT id, module_type, server_role, category, alert_type, enabled, channels," +
                "       escalation_group_id, threshold_json " +
                "FROM " + t.alertRule() + " " +
                "WHERE client_id = :c AND (project_id IS NULL OR project_id = :p) " +
                "  AND active = 1",
                Map.of("c", context.getClientId(), "p", context.getProjectId()),
                (rs, i) -> {
                    var r = new AgentContext.AlertRule();
                    r.setId(rs.getLong("id"));
                    String m = rs.getString("module_type");
                    r.setModule(m == null ? null : ModuleType.valueOf(m));
                    r.setServerRole(rs.getString("server_role"));
                    r.setCategory(rs.getString("category"));
                    r.setAlertType(rs.getString("alert_type"));
                    r.setEnabled(rs.getBoolean("enabled"));
                    String channels = rs.getString("channels");
                    r.setChannels(channels == null ? List.of() : Arrays.asList(channels.split(",")));
                    long egid = rs.getLong("escalation_group_id");
                    r.setEscalationGroupId(rs.wasNull() ? null : egid);
                    r.setThresholds(readJson(rs.getString("threshold_json")));
                    return r;
                });
        context.setRules(rules);
    }

    private void heartbeat() {
        jdbc.update(
                "UPDATE " + t.server() + " SET last_heartbeat = NOW(), status = 'UP'" +
                " WHERE agent_id = :a",
                new MapSqlParameterSource("a", props.getAgentId()));
    }

    private Map<String, Object> readJson(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try { return mapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception e) { return Map.of(); }
    }
}
