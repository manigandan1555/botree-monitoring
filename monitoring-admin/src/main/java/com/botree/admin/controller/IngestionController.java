package com.botree.admin.controller;

import com.botree.admin.attachment.AttachmentStore;
import com.botree.admin.entity.AlertAttachment;
import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.MaintenanceWindow;
import com.botree.admin.entity.MetricSample;
import com.botree.admin.repository.AlertAttachmentRepo;
import com.botree.admin.entity.Project;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.MaintenanceWindowRepo;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.repository.MetricSampleRepo;
import com.botree.admin.repository.ServerRepo;
import com.botree.admin.service.AlertEventService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Agent-facing ingestion — gated by AgentKeyFilter. Agents post self-describing
 * events; admin denormalises server_role / server_name so downstream notification
 * text can read "RNA_DB on rna-db-01" without extra joins.
 */
@Slf4j
@RestController
@RequestMapping("/api/internal/ingest")
@RequiredArgsConstructor
public class IngestionController {

    private final MetricSampleRepo metrics;
    private final AlertEventService alerts;
    private final ServerRepo servers;
    private final MaintenanceWindowRepo maintenanceWindows;
    private final ProjectRepo projects;
    private final AppUserRepo users;
    private final AlertAttachmentRepo attachmentsRepo;
    private final AttachmentStore attachmentStore;
    private final com.botree.admin.repository.IngestDlqRepo dlq;
    private final JdbcTemplate jdbc;
    private final MeterRegistry meter;
    private final ObjectMapper mapper = new ObjectMapper();

    private Counter metricsAccepted;
    private Counter usageAccepted;
    private Counter alertsAccepted;
    private Counter alertsSuppressed;
    private Timer   alertIngestTimer;

    @PostConstruct
    void initMeters() {
        metricsAccepted  = Counter.builder("monitoring.ingest.metrics").description("metric-sample rows accepted").register(meter);
        usageAccepted    = Counter.builder("monitoring.ingest.usage").description("usage-stat rows accepted").register(meter);
        alertsAccepted   = Counter.builder("monitoring.ingest.alerts").tag("outcome", "accepted").register(meter);
        alertsSuppressed = Counter.builder("monitoring.ingest.alerts").tag("outcome", "suppressed").register(meter);
        alertIngestTimer = Timer.builder("monitoring.ingest.alert.latency").description("alert ingest latency").register(meter);
    }

    public record MetricDto(Long clientId, Long projectId, Long serverId, String module,
                             String name, Double value, Map<String, Object> tags) {}

    @PostMapping("/metrics")
    public Map<String, Object> metrics(@RequestBody List<MetricDto> batch) {
        batch.forEach(m -> metrics.save(MetricSample.builder()
                .clientId(m.clientId()).projectId(m.projectId()).serverId(m.serverId())
                .moduleType(m.module()).metricName(m.name()).metricValue(m.value())
                .tagsJson(json(m.tags())).build()));
        metricsAccepted.increment(batch.size());
        return Map.of("accepted", batch.size());
    }

    public record UsageDto(Long clientId, Long projectId, String module,
                           int activeUsers, long usageCount,
                           LocalDateTime windowStart, LocalDateTime windowEnd) {}

    @PostMapping("/usage")
    public Map<String, Object> usage(@RequestBody List<UsageDto> batch) {
        for (UsageDto u : batch) {
            jdbc.update(
                "INSERT INTO bt_usage_stat (client_id, project_id, module_type, active_users," +
                " usage_count, window_start, window_end) VALUES (?,?,?,?,?,?,?)",
                u.clientId(), u.projectId(), u.module(), u.activeUsers(), u.usageCount(),
                u.windowStart(), u.windowEnd());
        }
        usageAccepted.increment(batch.size());
        return Map.of("accepted", batch.size());
    }

    public record AlertDto(Long clientId, Long projectId, Long serverId, Long ruleId,
                           String module, String category, String alertType,
                           String title, String message, Map<String, Object> payload,
                           String dedupKey, String correlationKey, String idempotencyKey,
                           // agent-reported, lower precedence than DB lookup
                           String serverRole, String serverName) {}

    @PostMapping("/alerts")
    public Map<String, Object> alert(@RequestBody AlertDto a) {
        try {
            return doAlert(a);
        } catch (Exception ex) {
            toDlq("alerts", a, ex);
            throw ex;
        }
    }

    private Map<String, Object> doAlert(AlertDto a) {
        return alertIngestTimer.record(() -> {
            String role = a.serverRole();
            String host = a.serverName();
            if (a.serverId() != null) {
                var sv = servers.findById(a.serverId()).orElse(null);
                if (sv != null) { role = sv.getServerRole(); host = sv.getHostname(); }
            }
            // Snapshot: was this alert raised inside a scheduled maintenance
            // window? Store a boolean + the window's reason so the mobile card
            // can show "silenced during 'DB patch cycle'" without an extra join.
            // The denormalisation survives if the window row is later deleted.
            boolean inWindow = false;
            String  windowReason = null;
            List<MaintenanceWindow> hits = maintenanceWindows.findActiveMatching(
                    a.clientId(), a.projectId(), a.serverId(), a.module(), LocalDateTime.now());
            if (!hits.isEmpty()) {
                inWindow = true;
                windowReason = hits.get(0).getReason();
            }

            // Project default assignee — pre-fills AlertEvent.assignedTo so a new
            // alert lands with an owner. Merge path (same dedup_key, OPEN)
            // ignores this field, so we don't overwrite a human's assignment.
            Long defaultAssignee = resolveDefaultAssignee(a.projectId());

            AlertEvent.AlertEventBuilder eb = AlertEvent.builder()
                    .clientId(a.clientId()).projectId(a.projectId()).serverId(a.serverId())
                    .ruleId(a.ruleId()).moduleType(a.module())
                    .serverRole(role).serverName(host)
                    .category(a.category()).alertType(a.alertType())
                    .title(renderTitle(a.title(), role, host))
                    .message(a.message())
                    .payloadJson(json(a.payload()))
                    .dedupKey(a.dedupKey()).correlationKey(a.correlationKey())
                    .status("OPEN")
                    .inMaintenance(inWindow)
                    .maintenanceReason(windowReason);
            if (defaultAssignee != null) {
                eb.assignedTo(defaultAssignee)
                  .assignedAt(LocalDateTime.now())
                  .assignedBy(null); // null = system auto-assign
            }
            AlertEvent e = eb.build();
            AlertEvent persisted = alerts.accept(e);
            if (persisted == null) { alertsSuppressed.increment(); return Map.of("status", "RESOLVED_PRIOR"); }
            alertsAccepted.increment();
            return Map.of("id", persisted.getId(), "status", persisted.getStatus());
        });
    }

    /**
     * One-shot agent upload: JSON alert payload + an attached file (e.g. the
     * last N lines of a crashing app log). Keeps the write atomic so the UI
     * never shows an alert whose attachment hasn't landed yet.
     *
     * Multipart parts:
     *   - alert: JSON serialisation of {@link AlertDto}
     *   - file : the attachment (optional; absence = plain alert)
     */
    @PostMapping(value = "/alert-with-attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> alertWithAttachment(@RequestPart("alert") String alertJson,
                                                     @RequestPart(value = "file", required = false) MultipartFile file) {
        AlertDto a;
        try { a = mapper.readValue(alertJson, AlertDto.class); }
        catch (Exception e) { throw new IllegalArgumentException("invalid alert json: " + e.getMessage()); }
        Map<String, Object> result = new java.util.HashMap<>(alert(a));
        Object idObj = result.get("id");
        if (idObj instanceof Long id && file != null && !file.isEmpty()) {
            try {
                String ref = attachmentStore.save(id, file.getOriginalFilename(), file.getInputStream());
                AlertAttachment saved = attachmentsRepo.save(AlertAttachment.builder()
                        .alertId(id)
                        .filename(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename())
                        .contentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType())
                        .sizeBytes(file.getSize())
                        .storageType("DISK")
                        .storageRef(ref)
                        .build());
                result.put("attachmentId", saved.getId());
            } catch (Exception e) {
                log.warn("attachment save failed for alert {}: {}", id, e.getMessage());
                result.put("attachmentError", e.getMessage());
            }
        }
        return result;
    }

    @PostMapping("/heartbeat")
    public Map<String, Object> heartbeat(@RequestParam String agentId) {
        jdbc.update("UPDATE bt_server SET last_heartbeat = NOW(), status = 'UP' WHERE agent_id = ?", agentId);
        return Map.of("status", "ok");
    }

    private String renderTitle(String base, String role, String host) {
        if (base == null) return null;
        if (role == null && host == null) return base;
        StringBuilder sb = new StringBuilder(base);
        if (role != null || host != null) {
            sb.append(" [");
            if (role != null) sb.append(role);
            if (role != null && host != null) sb.append(" @ ");
            if (host != null) sb.append(host);
            sb.append("]");
        }
        return sb.toString();
    }

    /**
     * Returns the project's configured default assignee if any — but only when
     * the user still exists, is not soft-deleted, and still has
     * {@code can_view_alerts} on the project (via explicit project grant or
     * parent-client blanket grant). Returns null for silent skip on any of
     * those checks so a stale default never auto-assigns to someone who no
     * longer belongs.
     */
    private Long resolveDefaultAssignee(Long projectId) {
        if (projectId == null) return null;
        Project pr = projects.findById(projectId).orElse(null);
        if (pr == null || pr.getDefaultAssigneeUserId() == null) return null;
        var user = users.findById(pr.getDefaultAssigneeUserId()).orElse(null);
        if (user == null || user.getDeletedAt() != null) return null;
        return pr.getDefaultAssigneeUserId();
    }

    private String json(Object o) {
        if (o == null) return null;
        try { return mapper.writeValueAsString(o); } catch (Exception e) { return null; }
    }

    /** Record a failed ingest to the DLQ. Best-effort — never throws itself. */
    private void toDlq(String source, Object payload, Exception ex) {
        try {
            dlq.save(com.botree.admin.entity.IngestDlq.builder()
                    .source(source)
                    .payloadJson(json(payload) == null ? "{}" : json(payload))
                    .errorMessage(ex.getClass().getSimpleName() + ": "
                            + (ex.getMessage() == null ? "" : ex.getMessage()))
                    .build());
        } catch (Exception e) {
            log.error("dlq write failed: {}", e.getMessage());
        }
    }
}
