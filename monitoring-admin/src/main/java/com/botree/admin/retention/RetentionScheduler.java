package com.botree.admin.retention;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Nightly cleanup of time-series data beyond the configured window. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetentionScheduler {

    private final JdbcTemplate jdbc;

    @Value("${retention.metric-days:30}")    private int metricDays;
    @Value("${retention.usage-days:90}")     private int usageDays;
    @Value("${retention.alert-days:180}")    private int alertDays;
    @Value("${retention.delivery-days:60}")  private int deliveryDays;
    @Value("${retention.audit-days:365}")    private int auditDays;

    @Scheduled(cron = "${retention.cron:0 15 3 * * *}")
    public void prune() {
        delete("bt_metric_sample",   "ts",         metricDays);
        delete("bt_usage_stat",      "window_end", usageDays);
        archiveAlertsThenDelete(alertDays);
        delete("bt_alert_delivery",  "sent_at",    deliveryDays);
        delete("bt_audit_log",       "created_at", auditDays);
        delete("bt_refresh_token",   "expires_at", 7);
        try {
            int n = jdbc.update("UPDATE bt_fcm_device SET active = 0 WHERE last_seen < NOW() - INTERVAL 60 DAY AND active = 1");
            if (n > 0) log.info("retention: deactivated {} stale FCM devices", n);
        } catch (Exception e) { log.warn("fcm cleanup failed: {}", e.getMessage()); }
    }

    /**
     * Archive-then-delete for bt_alert_event. INSERT ... SELECT copies rows
     * older than the window into bt_alert_event_archive (idempotent via
     * primary key — re-runs on overlap are no-ops), then DELETE removes them
     * from the live table. Keeps the live table fast while preserving history
     * for compliance / audit.
     */
    private void archiveAlertsThenDelete(int days) {
        try {
            int archived = jdbc.update("""
                INSERT IGNORE INTO bt_alert_event_archive
                    (id, client_id, project_id, server_id, rule_id, module_type,
                     server_role, server_name, category, alert_type, title, message,
                     payload_json, dedup_key, correlation_key, status, acked_by,
                     acked_at, resolved_at, created_at, archived_at)
                SELECT id, client_id, project_id, server_id, rule_id, module_type,
                       server_role, server_name, category, alert_type, title, message,
                       payload_json, dedup_key, correlation_key, status, acked_by,
                       acked_at, resolved_at, created_at, NOW()
                FROM bt_alert_event
                WHERE created_at < NOW() - INTERVAL ? DAY
            """, days);
            if (archived > 0) log.info("retention: archived {} alert_event rows", archived);
            int removed = jdbc.update(
                    "DELETE FROM bt_alert_event WHERE created_at < NOW() - INTERVAL ? DAY", days);
            if (removed > 0) log.info("retention: pruned {} rows from bt_alert_event", removed);
        } catch (Exception e) {
            log.warn("retention: archive bt_alert_event failed: {}", e.getMessage());
        }
    }

    private void delete(String table, String col, int days) {
        try {
            int n = jdbc.update("DELETE FROM " + table + " WHERE " + col + " < NOW() - INTERVAL ? DAY", days);
            if (n > 0) log.info("retention: pruned {} rows from {}", n, table);
        } catch (Exception e) {
            log.warn("retention: prune {} failed: {}", table, e.getMessage());
        }
    }
}
