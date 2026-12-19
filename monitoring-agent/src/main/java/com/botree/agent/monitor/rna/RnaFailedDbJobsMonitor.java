package com.botree.agent.monitor.rna;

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

/** Ports legacy executeRNA() — RNA failed scheduler jobs. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RnaFailedDbJobsMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.rna.failed-jobs.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.RNA)) return;
        if (!dao.hasRna()) return;
        String sql = queries.get(QueryNameConstants.SELECT_FAILED_RNA_DB_JOBS);
        if (sql == null) return;
        try {
            List<Map<String, Object>> rows = dao.queryForListSecondary(sql);
            if (rows.isEmpty()) return;
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.RNA).category("RNA_FAILED_DB_JOB").type(AlertType.CRITICAL)
                    .title("RNA failed scheduler jobs")
                    .message(rows.size() + " failed job(s) in RNA")
                    .payload(Map.of("rows", rows)).build());
        } catch (Exception e) {
            log.warn("RnaFailedDbJobsMonitor failed: {}", e.getMessage());
        }
    }
}
