package com.botree.agent.monitor.dms;

import com.botree.agent.channel.AlertDispatcher;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.AlertType;
import com.botree.agent.model.ModuleType;
import com.botree.agent.query.QueryNameConstants;
import com.botree.agent.query.QueryService;
import com.botree.agent.repository.AgentDaoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Ports legacy EventSchedulerDetailServiceImpl.execute() — DMS failed scheduler jobs. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DmsFailedDbJobsMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.dms.failed-jobs.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasDms()) return;
        String sql = queries.get(QueryNameConstants.SELECT_FAILED_DB_JOBS);
        if (sql == null) return;
        try {
            List<Map<String, Object>> rows = dao.queryForList(sql);
            if (rows.isEmpty()) return;
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.DMS).category("DMS_FAILED_DB_JOB").type(AlertType.CRITICAL)
                    .title("DMS failed scheduler jobs")
                    .message(rows.size() + " failed job(s) in DMS")
                    .payload(Map.of("rows", rows)).build());
        } catch (Exception e) {
            log.warn("DmsFailedDbJobsMonitor failed: {}", e.getMessage());
        }
    }
}
