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

/** Ports legacy executeRegionDayWiseSecondaryOrders. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DmsRegionSecondaryOrdersMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.dms.region-secondary.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasDms()) return;
        String sql = queries.get(QueryNameConstants.CALL_RegionDayWiseSecondaryOrders);
        if (sql == null) return;
        try {
            List<Map<String, Object>> rows = dao.queryForList(sql);
            if (rows.isEmpty()) return;
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.DMS).category("DMS_REGION_SECONDARY_ORDERS").type(AlertType.INFO)
                    .title("DMS region-wise secondary orders")
                    .message(rows.size() + " region row(s)")
                    .payload(Map.of("rows", rows)).build());
        } catch (Exception e) {
            log.warn("DmsRegionSecondaryOrdersMonitor failed: {}", e.getMessage());
        }
    }
}
