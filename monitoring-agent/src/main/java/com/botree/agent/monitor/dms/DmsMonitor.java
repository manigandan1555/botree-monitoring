package com.botree.agent.monitor.dms;

import com.botree.agent.channel.AlertDispatcher;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.metrics.MetricsWriter;
import com.botree.agent.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** DMS: failed scheduler jobs + active users / usage counters. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DmsMonitor {
    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final MetricsWriter metrics;
    private final @Qualifier("dmsDataSource") ObjectProvider<DataSource> dms;

    @Scheduled(fixedDelayString = "${monitor.dms.interval-ms:120000}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.DMS)) return;
        DataSource ds = dms.getIfAvailable();
        if (ds == null) return;

        JdbcTemplate jdbc = new JdbcTemplate(ds);
        failedJobs(jdbc);
        usage(jdbc);
    }

    private void failedJobs(JdbcTemplate jdbc) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT eventname, status, error_message, lastrunat " +
                "FROM eventschedulerdetails " +
                "WHERE status = 'FAILED' AND lastrunat > NOW() - INTERVAL 30 MINUTE");
        if (!rows.isEmpty()) {
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.DMS).category("JOB_FAILURE").type(AlertType.CRITICAL)
                    .title("DMS job failures")
                    .message(rows.size() + " job(s) failed in last 30m")
                    .payload(Map.of("samples", rows)).build());
        }
    }

    private void usage(JdbcTemplate jdbc) {
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT user_id) FROM user_session " +
                "WHERE last_access > NOW() - INTERVAL 15 MINUTE", Integer.class);
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE created_at > NOW() - INTERVAL 15 MINUTE",
                Long.class);
        metrics.writeUsage(ctx.getClientId(), ctx.getProjectId(), "DMS",
                active == null ? 0 : active,
                count == null ? 0 : count,
                LocalDateTime.now().minusMinutes(15), LocalDateTime.now());
    }
}
