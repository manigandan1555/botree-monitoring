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
 * Ports legacy executeSalesmanMasterCount — syncs SFA salesman master into DMS
 * staging table, then reads the DMS reconciliation view and dispatches a
 * summary alert. Excel attachment generation (legacy behaviour) is omitted
 * under Option C — the payload carries the recon rows for central rendering.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalesmanMasterCountMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.recon.salesman-master.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.SFA) || !ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasSfa() || !dao.hasDms()) return;

        String sfaSql = queries.get(QueryNameConstants.SELECT_SFA_SALESMAN_MASTER_COUNT);
        String delSql = queries.get(QueryNameConstants.DEL_SFA_SALESMAN_MASTER_COUNT);
        String insSql = queries.get(QueryNameConstants.INSERT_SFA_SALESMAN_MASTER_COUNT);
        String reconSql = queries.get(QueryNameConstants.SELECT_DMS_SFA_SALESMAN_MASTER_RECONCILIATION);
        if (sfaSql == null || reconSql == null) return;

        try {
            List<Map<String, Object>> sfaRows = dao.queryForListSFA(sfaSql);

            if (delSql != null) {
                try { dao.execute(delSql); } catch (Exception e) { log.warn("truncate failed: {}", e.getMessage()); }
            }
            if (insSql != null && !sfaRows.isEmpty()) {
                try { dao.bulkInsert(insSql, sfaRows); }
                catch (Exception e) { log.warn("bulk insert into DMS failed: {}", e.getMessage()); }
            }

            List<Map<String, Object>> recon = dao.queryForList(reconSql);
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.SFA).category("RECON_SALESMAN_MASTER_COUNT").type(AlertType.INFO)
                    .title("Salesman master count — SFA vs DMS")
                    .message("sfaRows=" + sfaRows.size() + " reconRows=" + recon.size())
                    .payload(Map.of("sfa", sfaRows, "recon", recon)).build());
        } catch (Exception e) {
            log.warn("SalesmanMasterCountMonitor failed: {}", e.getMessage());
        }
    }
}
