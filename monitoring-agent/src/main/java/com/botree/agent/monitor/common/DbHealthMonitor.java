package com.botree.agent.monitor.common;

import com.botree.agent.channel.AlertDispatcher;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.metrics.MetricsWriter;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.AlertType;
import com.botree.agent.model.MetricSample;
import com.botree.agent.model.ModuleType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/**
 * Generic DB health checks (slowness + locks) that run against whichever target
 * datasources are wired on this host. Target DS beans ({@code sfaDataSource},
 * {@code dmsDataSource}, {@code rnaDataSource}) are provided by legacy
 * configuration where present; this monitor just probes what it finds.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbHealthMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final MetricsWriter metrics;
    private final List<MonitoredTarget> targets;

    @Scheduled(fixedDelayString = "${monitor.db.health.interval-ms:60000}")
    public void probe() {
        for (MonitoredTarget t : targets) {
            if (!ctx.isModuleEnabled(t.module())) continue;
            try { probeOne(t); }
            catch (Exception e) { log.warn("probe failed [{}]: {}", t.module(), e.getMessage()); }
        }
    }

    private void probeOne(MonitoredTarget t) {
        JdbcTemplate jdbc = new JdbcTemplate(t.dataSource());

        // Slowness: long-running queries
        List<Map<String, Object>> slow = jdbc.queryForList(
                "SELECT ID, TIME, INFO FROM information_schema.PROCESSLIST " +
                "WHERE COMMAND != 'Sleep' AND TIME > ? LIMIT 20",
                t.slowSeconds());
        metrics.writeMetric(MetricSample.builder()
                .module(t.module()).name("db.slow.query.count")
                .value((double) slow.size()).build());
        if (!slow.isEmpty()) {
            dispatcher.dispatch(AlertEvent.builder()
                    .module(t.module()).category("DB_SLOWNESS")
                    .type(slow.size() > 5 ? AlertType.CRITICAL : AlertType.WARNING)
                    .title("Slow queries on " + t.module())
                    .message(slow.size() + " queries exceeded " + t.slowSeconds() + "s")
                    .payload(Map.of("samples", slow)).build());
        }

        // Locks (InnoDB)
        Integer locks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.INNODB_TRX WHERE trx_state = 'LOCK WAIT'",
                Integer.class);
        metrics.writeMetric(MetricSample.builder()
                .module(t.module()).name("db.lock.wait.count")
                .value(locks == null ? 0.0 : locks.doubleValue()).build());
        if (locks != null && locks > 0) {
            dispatcher.dispatch(AlertEvent.builder()
                    .module(t.module()).category("DB_LOCK")
                    .type(AlertType.WARNING)
                    .title("Lock waits on " + t.module())
                    .message(locks + " transactions waiting on locks").build());
        }
    }

    public record MonitoredTarget(ModuleType module, DataSource dataSource, int slowSeconds) {}
}
