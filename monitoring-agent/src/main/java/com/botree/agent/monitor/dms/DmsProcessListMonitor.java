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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Ports legacy executeDBProcessList — long-running DB queries + locks on the DMS instance.
 * De-duplicates alerts via SHA-256 row signature stored in monitoring DB
 * ({@link QueryNameConstants#CHECK_DB_PROCESSLIST_ALREADY_SENT} /
 * {@link QueryNameConstants#INSERT_NEW_DB_PROCESSLIST}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DmsProcessListMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AgentDaoRepository dao;
    private final QueryService queries;

    @Scheduled(cron = "${monitor.dms.processlist.cron:-}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.DMS)) return;
        if (!dao.hasDms()) return;
        String selectSql = queries.get(QueryNameConstants.SELECT_DB_PROCESSLIST_JOBS);
        if (selectSql == null) return;
        try {
            List<Map<String, Object>> rows = dao.queryForList(selectSql);
            if (rows.isEmpty()) return;

            String checkSql = queries.get(QueryNameConstants.CHECK_DB_PROCESSLIST_ALREADY_SENT);
            String insertSql = queries.get(QueryNameConstants.INSERT_NEW_DB_PROCESSLIST);

            List<Map<String, Object>> fresh = new ArrayList<>();
            long longRunning = 0, locking = 0;
            for (Map<String, Object> row : rows) {
                String sig = signature(row);
                if (checkSql != null && alreadyAlerted(checkSql, sig)) continue;
                if (insertSql != null) {
                    try { dao.update(insertSql, sig); } catch (Exception ignored) {}
                }
                fresh.add(row);
                Object timeObj = row.get("TIME");
                if (timeObj instanceof Number n && n.longValue() > 600) longRunning++;
                Object state = row.get("STATE");
                if (state != null && state.toString().toLowerCase().contains("lock")) locking++;
            }
            if (fresh.isEmpty()) return;

            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.DMS).category("DMS_DB_PROCESSLIST").type(AlertType.WARNING)
                    .title("DMS DB processlist — long-running / locks")
                    .message(fresh.size() + " new process(es), longRunning=" + longRunning + " locking=" + locking)
                    .payload(Map.of("rows", fresh, "longRunning", longRunning, "locking", locking))
                    .build());
        } catch (Exception e) {
            log.warn("DmsProcessListMonitor failed: {}", e.getMessage());
        }
    }

    private boolean alreadyAlerted(String sql, String signature) {
        try {
            Integer cnt = dao.queryForObject(sql, Integer.class, signature);
            return cnt != null && cnt > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String signature(Map<String, Object> r) {
        String raw = String.valueOf(r.get("ID")) + "|" +
                     String.valueOf(r.get("USER")) + "|" +
                     String.valueOf(r.get("HOST")) + "|" +
                     String.valueOf(r.get("DB")) + "|" +
                     String.valueOf(r.get("COMMAND")) + "|" +
                     String.valueOf(r.get("STATE")) + "|" +
                     String.valueOf(r.get("INFO"));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return raw;
        }
    }
}
