package com.botree.agent.ingest;

import com.botree.agent.config.AgentProperties;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.MetricSample;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * All agent -> admin traffic. Preferred over direct-DB writes: agents don't
 * need DB creds, admin validates/rate-limits, and agents can live in isolated
 * networks with only outbound HTTPS to the admin service.
 *
 * Every public send method is {@code @Async("alertExecutor")} — the agent fires
 * and forgets, never blocking the probe thread on the HTTP round-trip and never
 * propagating a failure. If admin is down, {@link #post} logs and moves on; the
 * agent keeps running normally.
 */
@Slf4j
@Component
public class AdminIngestClient {

    private final AgentProperties props;
    @Value("${admin.base-url:}")   private String baseUrl;
    @Value("${admin.agent-key:}")  private String agentKey;
    private final RestTemplate rest = new RestTemplate();

    public AdminIngestClient(AgentProperties props) { this.props = props; }

    @Async("alertExecutor")
    public void sendMetrics(List<MetricSample> batch) {
        post("/api/internal/ingest/metrics", batch.stream().map(m -> Map.of(
                "clientId",  m.getClientId(),
                "projectId", m.getProjectId(),
                "serverId",  m.getServerId(),
                "module",    m.getModule() == null ? null : m.getModule().name(),
                "name",      m.getName(),
                "value",     m.getValue(),
                "tags",      m.getTags() == null ? Map.of() : m.getTags()
        )).toList());
    }

    @Async("alertExecutor")
    public void sendAlert(AlertEvent e) {
        java.util.HashMap<String, Object> body = new java.util.HashMap<>();
        body.put("clientId",       e.getClientId());
        body.put("projectId",      e.getProjectId());
        body.put("serverId",       e.getServerId());
        body.put("ruleId",         e.getRuleId());
        body.put("module",         e.getModule() == null ? null : e.getModule().name());
        body.put("category",       e.getCategory());
        body.put("alertType",      e.getType() == null ? null : e.getType().name());
        body.put("title",          e.getTitle());
        body.put("message",        e.getMessage());
        body.put("payload",        e.getPayload() == null ? Map.of() : e.getPayload());
        body.put("dedupKey",       e.getDedupKey());
        body.put("correlationKey", e.getCorrelationKey());
        body.put("idempotencyKey", e.getIdempotencyKey());
        body.put("serverRole",     e.getServerRole()  != null ? e.getServerRole()  : props.getServerRole());
        body.put("serverName",     e.getServerName()  != null ? e.getServerName()  : props.getHostname());
        post("/api/internal/ingest/alerts", body);
    }

    @Async("alertExecutor")
    public void sendUsage(String module, int activeUsers, long usageCount,
                           LocalDateTime start, LocalDateTime end) {
        post("/api/internal/ingest/usage", List.of(Map.of(
                "clientId", nn(), "projectId", nn(), "module", module,
                "activeUsers", activeUsers, "usageCount", usageCount,
                "windowStart", start, "windowEnd", end)));
    }

    /**
     * One-shot alert + attachment upload. Used by the port-health monitor to
     * ship the failing app's log tail alongside the alert in a single call.
     * Admin persists the alert, then persists the file linked to it.
     */
    @Async("alertExecutor")
    public void sendAlertWithAttachment(AlertEvent e, byte[] fileBytes,
                                          String filename, String contentType) {
        if (baseUrl == null || baseUrl.isBlank()) { log.debug("admin.base-url not set — skip"); return; }
        try {
            java.util.HashMap<String, Object> body = new java.util.HashMap<>();
            body.put("clientId",       e.getClientId());
            body.put("projectId",      e.getProjectId());
            body.put("serverId",       e.getServerId());
            body.put("ruleId",         e.getRuleId());
            body.put("module",         e.getModule() == null ? null : e.getModule().name());
            body.put("category",       e.getCategory());
            body.put("alertType",      e.getType() == null ? null : e.getType().name());
            body.put("title",          e.getTitle());
            body.put("message",        e.getMessage());
            body.put("payload",        e.getPayload() == null ? Map.of() : e.getPayload());
            body.put("dedupKey",       e.getDedupKey());
            body.put("correlationKey", e.getCorrelationKey());
            body.put("idempotencyKey", e.getIdempotencyKey());
            body.put("serverRole",     e.getServerRole()  != null ? e.getServerRole()  : props.getServerRole());
            body.put("serverName",     e.getServerName()  != null ? e.getServerName()  : props.getHostname());

            String alertJson = new ObjectMapper().writeValueAsString(body);

            MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
            HttpHeaders alertHeaders = new HttpHeaders();
            alertHeaders.setContentType(MediaType.APPLICATION_JSON);
            parts.add("alert", new HttpEntity<>(alertJson, alertHeaders));

            if (fileBytes != null && fileBytes.length > 0) {
                HttpHeaders fileHeaders = new HttpHeaders();
                fileHeaders.setContentType(MediaType.parseMediaType(
                        contentType == null ? "application/octet-stream" : contentType));
                ByteArrayResource res = new ByteArrayResource(fileBytes) {
                    @Override public String getFilename() { return filename == null ? "attachment" : filename; }
                };
                parts.add("file", new HttpEntity<>(res, fileHeaders));
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            headers.set("X-Agent-Id",  props.getAgentId());
            headers.set("X-Agent-Key", agentKey);
            rest.exchange(baseUrl + "/api/internal/ingest/alert-with-attachment",
                    HttpMethod.POST, new HttpEntity<>(parts, headers), String.class);
        } catch (Exception ex) {
            log.warn("admin alert+attachment ingest failed: {}", ex.getMessage());
        }
    }

    @Async("alertExecutor")
    public void heartbeat() {
        post("/api/internal/ingest/heartbeat?agentId=" + props.getAgentId(), Map.of());
    }

    private void post(String path, Object body) {
        if (baseUrl == null || baseUrl.isBlank()) { log.debug("admin.base-url not set — skip"); return; }
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Agent-Id",  props.getAgentId());
            h.set("X-Agent-Key", agentKey);
            rest.exchange(baseUrl + path, HttpMethod.POST, new HttpEntity<>(body, h), String.class);
        } catch (Exception ex) {
            log.warn("admin ingest {} failed: {}", path, ex.getMessage());
        }
    }

    private Object nn() { return null; /* hydrated by admin from the agent's registered context — simplified */ }
}
