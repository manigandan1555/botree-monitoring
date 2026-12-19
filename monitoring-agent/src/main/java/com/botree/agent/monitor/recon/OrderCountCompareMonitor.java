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

/**
 * Ports legacy executeOrderCountCompare — four-way order count reconciliation
 * across SFA, DMS, RNA (and RDF, which rides on the RNA query).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCountCompareMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.recon.order-compare.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.SFA)
                || !ctx.isModuleEnabled(ModuleType.DMS)
                || !ctx.isModuleEnabled(ModuleType.RNA)) return;
        if (!dao.hasSfa() || !dao.hasDms() || !dao.hasRna()) return;

        String sfaSql = queries.get(QueryNameConstants.SELECT_SFA_SUMMARY_ORDERS_COUNT);
        String dmsSql = queries.get(QueryNameConstants.SELECT_DMS_SUMMARY_ORDERS_COUNT);
        String rnaSql = queries.get(QueryNameConstants.SELECT_RNA_RDF_ORDERS_COUNT);
        if (sfaSql == null || dmsSql == null || rnaSql == null) return;

        try {
            List<Map<String, Object>> sfa = dao.queryForListSFA(sfaSql);
            List<Map<String, Object>> dms = dao.queryForList(dmsSql);
            List<Map<String, Object>> rna = dao.queryForListSecondary(rnaSql);
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.SFA).category("RECON_ORDER_COUNT_COMPARE").type(AlertType.INFO)
                    .title("Order count — SFA/DMS/RNA/RDF compare")
                    .message("SFA=" + sfa.size() + " DMS=" + dms.size() + " RNA/RDF=" + rna.size())
                    .payload(Map.of("sfa", sfa, "dms", dms, "rna", rna)).build());
        } catch (Exception e) {
            log.warn("OrderCountCompareMonitor failed: {}", e.getMessage());
        }
    }
}
