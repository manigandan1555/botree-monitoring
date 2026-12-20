package com.botree.admin.watcher;

import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.Server;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.repository.ServerRepo;
import com.botree.admin.service.AlertEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * "Who watches the watcher." Periodically checks {@code bt_server.last_heartbeat}
 * for every agent-enabled server. If a heartbeat is older than
 * {@code agent-health.stale-minutes}, emits a CRITICAL
 * {@code AGENT_UNREACHABLE} alert and flips {@code status} to DOWN. When the
 * heartbeat resumes, emits an INFO {@code AGENT_RECOVERED} alert that
 * auto-resolves the prior OPEN alert via the correlation key.
 *
 * <p>Idempotent: the DOWN alert uses the {@code AlertEventService.accept} merge
 * path (dedup_key keyed by server id), so repeated sweeps increment
 * occurrenceCount rather than spamming new rows.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentHealthWatcher {

    private final ServerRepo servers;
    private final ProjectRepo projects;
    private final AlertEventService alerts;

    @Value("${agent-health.stale-minutes:5}")
    private long staleMinutes;

//    @Scheduled(cron = "${agent-health.cron:30 * * * * *}")
    public void sweep() {
        LocalDateTime cutoff = LocalDateTime.now().minus(Duration.ofMinutes(staleMinutes));

        // ---- Still down ----
        for (Server srv : servers.findStaleAgents(cutoff)) {
            try { reportDown(srv, cutoff); }
            catch (Exception e) { log.warn("agent-down report failed for server {}: {}", srv.getId(), e.getMessage()); }
        }

        // ---- Recovered ----
        for (Server srv : servers.findRecoveredAgents(cutoff)) {
            try { reportRecovery(srv); }
            catch (Exception e) { log.warn("agent-recovered report failed for server {}: {}", srv.getId(), e.getMessage()); }
        }
    }

    private void reportDown(Server srv, LocalDateTime cutoff) {
        if (!"DOWN".equals(srv.getStatus())) {
            srv.setStatus("DOWN");
            servers.save(srv);
        }
        long minsSilent = srv.getLastHeartbeat() == null
                ? -1
                : Duration.between(srv.getLastHeartbeat(), LocalDateTime.now()).toMinutes();

        Long clientId = resolveClientId(srv);
        if (clientId == null) {
            log.warn("agent-down: can't resolve clientId for server {} — skipping alert", srv.getId());
            return;
        }
        AlertEvent e = AlertEvent.builder()
                .clientId(clientId)
                .projectId(srv.getProjectId())
                .serverId(srv.getId())
                .moduleType(srv.getModuleType())
                .serverRole(srv.getServerRole())
                .serverName(srv.getHostname())
                .category("AGENT_UNREACHABLE")
                .alertType("CRITICAL")
                .title("Agent unreachable: " + srv.getHostname())
                .message(minsSilent < 0
                        ? "No heartbeat ever received from agent " + srv.getAgentId() + "."
                        : "No heartbeat from agent " + srv.getAgentId() + " for " + minsSilent + " minute(s).")
                .dedupKey("agent-down|" + srv.getId())
                .correlationKey("agent|" + srv.getId())
                .status("OPEN")
                .build();
        alerts.accept(e);
    }

    private void reportRecovery(Server srv) {
        srv.setStatus("UP");
        servers.save(srv);

        Long clientId = resolveClientId(srv);
        if (clientId == null) return;
        AlertEvent e = AlertEvent.builder()
                .clientId(clientId)
                .projectId(srv.getProjectId())
                .serverId(srv.getId())
                .moduleType(srv.getModuleType())
                .serverRole(srv.getServerRole())
                .serverName(srv.getHostname())
                .category("AGENT_RECOVERED")
                .alertType("INFO")
                .title("Agent recovered: " + srv.getHostname())
                .message("Heartbeat from agent " + srv.getAgentId() + " resumed.")
                .correlationKey("agent|" + srv.getId())    // auto-resolves the DOWN alert
                .status("OPEN")
                .build();
        alerts.accept(e);
    }

    /** Server → project → client_id. AlertEvent.clientId is NOT NULL. */
    private Long resolveClientId(Server srv) {
        if (srv.getProjectId() == null) return null;
        return projects.findById(srv.getProjectId()).map(p -> p.getClientId()).orElse(null);
    }
}
