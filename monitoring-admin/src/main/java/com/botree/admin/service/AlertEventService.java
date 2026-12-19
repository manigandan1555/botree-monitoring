package com.botree.admin.service;

import com.botree.admin.entity.AlertEvent;
import com.botree.admin.notify.NotificationFanOut;
import com.botree.admin.repository.AlertEventRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Centralised alert lifecycle:
 *  - <b>recovery:</b> an INFO event with "recovered" in its title + correlation_key
 *    auto-resolves prior OPEN alerts sharing that key.
 *  - <b>dedup / merge:</b> when the same dedup_key fires again while the previous
 *    alert is still OPEN (not ACKED / RESOLVED / DISMISSED) and the previous
 *    alert was created within {@code alerts.dedup-window-minutes} (default 24h),
 *    the new occurrence is <b>merged</b> into the existing alert:
 *      • occurrence_count is incremented
 *      • last_occurred_at is bumped to NOW
 *      • message + payload are refreshed to the latest snapshot
 *      • NO new FCM push (to avoid alert storm) — mobile sees the count tick
 *        live via the {@code alert.repeated} SSE event
 *  - once a user acts on the alert (ack / resolve / dismiss), the next
 *    occurrence of the same dedup_key is treated as a <b>new incident</b>
 *    (new row, full fan-out). This matches user intent: "I handled it; if it
 *    comes back that's a new problem to look at."
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertEventService {

    private final AlertEventRepo repo;
    private final NotificationFanOut fanOut;

    /** Default 24h — tune down for noisier environments or up for slow burns. */
    @Value("${alerts.dedup-window-minutes:1440}")
    private int dedupWindowMinutes;

    /**
     * @return the persisted alert — either a new row, the existing OPEN row
     *         (merged case), or null for a recovery event that only auto-resolved
     *         prior alerts.
     */
    public AlertEvent accept(AlertEvent incoming) {
        // ---- Recovery short-circuit ----
        if ("INFO".equals(incoming.getAlertType())
                && incoming.getCorrelationKey() != null
                && incoming.getTitle() != null
                && incoming.getTitle().toLowerCase().contains("recovered")) {
            autoResolve(incoming.getCorrelationKey());
            return null;
        }

        // ---- Dedup / merge into an OPEN alert ----
        if (incoming.getDedupKey() != null) {
            LocalDateTime cutoff = LocalDateTime.now().minus(Duration.ofMinutes(dedupWindowMinutes));
            List<AlertEvent> existing = repo.findByStatusAndDedupKey("OPEN", incoming.getDedupKey());
            for (AlertEvent e : existing) {
                if (e.getCreatedAt() == null || e.getCreatedAt().isBefore(cutoff)) continue;
                return mergeInto(e, incoming);
            }
        }

        // ---- New alert ----
        if (incoming.getStatus() == null) incoming.setStatus("OPEN");
        if (incoming.getOccurrenceCount() <= 0) incoming.setOccurrenceCount(1);
        if (incoming.getLastOccurredAt() == null) incoming.setLastOccurredAt(LocalDateTime.now());
        AlertEvent saved = repo.save(incoming);
        fanOut.send(saved);
        return saved;
    }

    /**
     * Bump the existing alert's counters + refresh the volatile fields. The
     * fan-out is a repeat-only SSE event — no new FCM push, no new email, no
     * new escalation. The existing alert's original fan-out still owns the
     * notification chain.
     */
    private AlertEvent mergeInto(AlertEvent existing, AlertEvent incoming) {
        existing.setOccurrenceCount(existing.getOccurrenceCount() + 1);
        existing.setLastOccurredAt(LocalDateTime.now());
        // Refresh the human-visible payload with the latest observation; title
        // stays the same so the thread identity is stable.
        if (incoming.getMessage()     != null) existing.setMessage(incoming.getMessage());
        if (incoming.getPayloadJson() != null) existing.setPayloadJson(incoming.getPayloadJson());
        AlertEvent merged = repo.save(existing);
        fanOut.notifyRepeat(merged);
        log.debug("alert {} merged — occurrence_count={}", merged.getId(), merged.getOccurrenceCount());
        return merged;
    }

    private void autoResolve(String correlationKey) {
        for (AlertEvent e : repo.findByStatusAndCorrelationKey("OPEN", correlationKey)) {
            e.setStatus("RESOLVED");
            e.setResolvedAt(LocalDateTime.now());
            repo.save(e);
        }
    }
}
