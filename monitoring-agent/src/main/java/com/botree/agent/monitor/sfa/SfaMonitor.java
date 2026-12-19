package com.botree.agent.monitor.sfa;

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

@Slf4j
@Component
@RequiredArgsConstructor
public class SfaMonitor {
    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final MetricsWriter metrics;
    private final @Qualifier("sfaDataSource") ObjectProvider<DataSource> sfa;

    @Scheduled(fixedDelayString = "${monitor.sfa.interval-ms:120000}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.SFA)) return;
        DataSource ds = sfa.getIfAvailable();
        if (ds == null) return;

        JdbcTemplate jdbc = new JdbcTemplate(ds);
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT salesman_id) FROM salesman_activity " +
                "WHERE activity_time > NOW() - INTERVAL 1 HOUR", Integer.class);
        Long orders = jdbc.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE created_at > NOW() - INTERVAL 1 HOUR",
                Long.class);
        metrics.writeUsage(ctx.getClientId(), ctx.getProjectId(), "SFA",
                active == null ? 0 : active,
                orders == null ? 0 : orders,
                LocalDateTime.now().minusHours(1), LocalDateTime.now());
    }
}
