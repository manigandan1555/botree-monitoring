package com.botree.agent.monitor.recon;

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

/** Ports legacy executePDAOrdersCount — reconciles PDA (SFA) order counts with DMS. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PdaOrderCountMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.recon.pda-orders.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.SFA) || !ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasSfa() || !dao.hasDms()) return;
        String dmsSql = queries.get(QueryNameConstants.SELECT_PDA_ORDERS_COUNT);
        String sfaSql = queries.get(QueryNameConstants.SELECT_SFA_ORDERS_COUNT);
        if (dmsSql == null || sfaSql == null) return;
        try {
            List<Map<String, Object>> dms = dao.queryForList(dmsSql);
            List<Map<String, Object>> sfa = dao.queryForListSFA(sfaSql);
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.SFA).category("RECON_PDA_ORDER_COUNT").type(AlertType.INFO)
                    .title("PDA order count — SFA vs DMS")
                    .message("DMS rows=" + dms.size() + " SFA rows=" + sfa.size())
                    .payload(Map.of("dms", dms, "sfa", sfa)).build());
        } catch (Exception e) {
            log.warn("PdaOrderCountMonitor failed: {}", e.getMessage());
        }
    }
}
