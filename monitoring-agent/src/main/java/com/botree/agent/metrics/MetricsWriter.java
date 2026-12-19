package com.botree.agent.metrics;

import com.botree.agent.config.TableNames;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.MetricSample;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Writes metrics, usage stats and alert events to the shared monitoring DB. */
@Slf4j
@Component
@RequiredArgsConstructor
public class MetricsWriter {

    private final @Qualifier("monitoringJdbc") NamedParameterJdbcTemplate jdbc;
    private final TableNames t;
    private final ObjectMapper mapper = new ObjectMapper();

    public void writeMetric(MetricSample s) {
        jdbc.update(
            "INSERT INTO " + t.metricSample() +
            " (client_id, project_id, server_id, module_type, metric_name, metric_value, tags_json)" +
            " VALUES (:client, :project, :server, :module, :name, :value, :tags)",
            new MapSqlParameterSource()
                .addValue("client",  s.getClientId())
                .addValue("project", s.getProjectId())
                .addValue("server",  s.getServerId())
                .addValue("module",  s.getModule() == null ? null : s.getModule().name())
                .addValue("name",    s.getName())
                .addValue("value",   s.getValue())
                .addValue("tags",    json(s.getTags())));
    }

    public void writeUsage(Long clientId, Long projectId, String module,
                           int activeUsers, long usageCount,
                           java.time.LocalDateTime start, java.time.LocalDateTime end) {
        jdbc.update(
            "INSERT INTO " + t.usageStat() +
            " (client_id, project_id, module_type, active_users, usage_count, window_start, window_end)" +
            " VALUES (:c, :p, :m, :au, :uc, :ws, :we)",
            new MapSqlParameterSource()
                .addValue("c", clientId).addValue("p", projectId).addValue("m", module)
                .addValue("au", activeUsers).addValue("uc", usageCount)
                .addValue("ws", start).addValue("we", end));
    }

    public Long writeAlertEvent(AlertEvent e) {
        jdbc.update(
            "INSERT INTO " + t.alertEvent() +
            " (client_id, project_id, server_id, rule_id, module_type," +
            "  category, alert_type, title, message, payload_json)" +
            " VALUES (:c, :p, :s, :r, :m, :cat, :t, :title, :msg, :payload)",
            new MapSqlParameterSource()
                .addValue("c", e.getClientId())
                .addValue("p", e.getProjectId())
                .addValue("s", e.getServerId())
                .addValue("r", e.getRuleId())
                .addValue("m", e.getModule() == null ? null : e.getModule().name())
                .addValue("cat", e.getCategory())
                .addValue("t", e.getType() == null ? null : e.getType().name())
                .addValue("title", e.getTitle())
                .addValue("msg", e.getMessage())
                .addValue("payload", json(e.getPayload())));
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", new MapSqlParameterSource(), Long.class);
    }

    public void recordDelivery(Long alertEventId, String channel, String recipient,
                                String status, String error) {
        jdbc.update(
            "INSERT INTO " + t.alertDelivery() +
            " (alert_event_id, channel, recipient, status, error_message)" +
            " VALUES (:a, :ch, :r, :st, :err)",
            new MapSqlParameterSource()
                .addValue("a", alertEventId).addValue("ch", channel)
                .addValue("r", recipient).addValue("st", status).addValue("err", error));
    }

    private String json(Object o) {
        if (o == null) return null;
        try { return mapper.writeValueAsString(o); }
        catch (JsonProcessingException ex) { log.warn("json serialize failed", ex); return null; }
    }
}
