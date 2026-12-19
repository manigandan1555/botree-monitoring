package com.botree.admin.watcher;

import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.Client;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.service.AlertEventService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Canary pipeline test — the "watcher of the watcher of the watcher."
 *
 * <p>On a schedule, builds an INFO {@code SYNTHETIC_PROBE} alert and runs it
 * through {@link AlertEventService#accept} — the same path real agent ingest
 * uses. Then verifies the row actually landed in the DB within a few seconds.
 * Increments two Prometheus counters:
 *
 * <ul>
 *   <li>{@code monitoring.synthetic.probe{outcome=ok}} — pipeline healthy.</li>
 *   <li>{@code monitoring.synthetic.probe{outcome=fail}} — persistence failed
 *       OR verification couldn't find the row we just wrote.</li>
 * </ul>
 *
 * <p>Ops wire a {@code bt_alert_rule} matching {@code category=SYNTHETIC_PROBE}
 * routed to whatever channel they trust (FCM, Teams, PagerDuty). While probes
 * keep arriving the pipeline is healthy; the day they stop, something is
 * broken end-to-end — exactly the silent failure mode we need to catch.
 *
 * <p>Disabled by default; enable with {@code synthetic-probe.enabled=true}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyntheticProbe {

    private final AlertEventService alerts;
    private final AlertEventRepo repo;
    private final ClientRepo clients;
    private final MeterRegistry meter;

    @Value("${synthetic-probe.enabled:false}")
    private boolean enabled;

    @Value("${synthetic-probe.client-id:}")
    private String canaryClientIdStr;

    private Counter ok;
    private Counter fail;

    @PostConstruct
    void initMeters() {
        ok   = Counter.builder("monitoring.synthetic.probe").tag("outcome", "ok").register(meter);
        fail = Counter.builder("monitoring.synthetic.probe").tag("outcome", "fail").register(meter);
    }

    @Scheduled(cron = "${synthetic-probe.cron:0 */15 * * * *}")
    public void run() {
        if (!enabled) return;

        Long clientId = resolveCanaryClientId();
        if (clientId == null) {
            log.warn("synthetic-probe: no canary client — set synthetic-probe.client-id or create any client");
            fail.increment();
            return;
        }

        String nonce = UUID.randomUUID().toString();
        String dedup = "synthetic|" + nonce;
        LocalDateTime before = LocalDateTime.now();

        try {
            AlertEvent e = AlertEvent.builder()
                    .clientId(clientId)
                    .category("SYNTHETIC_PROBE")
                    .alertType("INFO")
                    .title("Synthetic pipeline probe")
                    .message("nonce=" + nonce + " · pipeline is alive")
                    .dedupKey(dedup)
                    .status("OPEN")
                    .build();
            alerts.accept(e);
        } catch (Exception ex) {
            fail.increment();
            log.error("synthetic-probe: accept() threw: {}", ex.getMessage(), ex);
            return;
        }

        // Verify persistence — the alert should be in the DB, with occurrence_count ≥ 1
        // (it might have merged with an earlier OPEN probe if the dedup window hasn't closed).
        Optional<AlertEvent> found = repo.findByStatusAndDedupKey("OPEN", dedup).stream().findFirst();
        if (found.isEmpty()) {
            // Fall back to a broader lookup — the merge path keeps a stable dedup_key
            // across occurrences, so any OPEN SYNTHETIC_PROBE from the last few minutes counts.
            found = repo.findRecentForClients(List.of(clientId)).stream()
                    .filter(a -> "SYNTHETIC_PROBE".equals(a.getCategory()))
                    .filter(a -> a.getCreatedAt() != null && a.getCreatedAt().isAfter(before.minusMinutes(1)))
                    .findFirst();
        }
        if (found.isPresent()) {
            ok.increment();
            log.debug("synthetic-probe OK · alertId={}", found.get().getId());
        } else {
            fail.increment();
            log.error("synthetic-probe: accept() returned but row was not found for dedup={}", dedup);
        }
    }

    private Long resolveCanaryClientId() {
        if (canaryClientIdStr != null && !canaryClientIdStr.isBlank()) {
            try { return Long.parseLong(canaryClientIdStr.trim()); }
            catch (NumberFormatException ignored) {}
        }
        // Fallback: use the first client in the DB — fine for single-tenant deploys.
        return clients.findAll().stream().findFirst().map(Client::getId).orElse(null);
    }
}
