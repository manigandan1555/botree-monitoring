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

/**
 * Ports legacy executeSalesmanRouteWiseCustomersMissing — runs the SFA→DMS
 * salesman-customer sync and the diff stored procedure. Legacy implementation
 * dispatched no alert on success; we emit an INFO event on completion.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalesmanRouteCustomersMissingMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.recon.salesman-route-customers-missing.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.SFA) || !ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasSfa() || !dao.hasDms()) return;

        String callInsert = queries.get(QueryNameConstants.CALL_INSERT_DMS_SALESMAN_WISE_CUSTOMER);
        String callDiff   = queries.get(QueryNameConstants.CALL_INSERT_Diff_DMS_SALESMAN_WISE_CUSTOMER);
        if (callInsert == null || callDiff == null) return;

        try {
            dao.execute(callInsert);
            dao.execute(callDiff);
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.SFA).category("RECON_SALESMAN_ROUTE_CUSTOMERS_MISSING").type(AlertType.INFO)
                    .title("Salesman route customers missing — diff refreshed")
                    .message("stored procedures executed").build());
        } catch (Exception e) {
            log.warn("SalesmanRouteCustomersMissingMonitor failed: {}", e.getMessage());
        }
    }
}
