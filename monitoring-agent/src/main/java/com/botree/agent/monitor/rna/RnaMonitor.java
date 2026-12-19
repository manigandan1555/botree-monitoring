package com.botree.agent.monitor.rna;

import com.botree.agent.channel.AlertDispatcher;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.AlertType;
import com.botree.agent.model.ModuleType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

/** RNA-specific: report generation failures, data-prep procedure log errors. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RnaMonitor {

    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final @Qualifier("rnaDataSource") ObjectProvider<DataSource> rna;

    @Scheduled(fixedDelayString = "${monitor.rna.interval-ms:120000}")
    public void probe() {
        if (!ctx.isModuleEnabled(ModuleType.RNA)) return;
        DataSource ds = rna.getIfAvailable();
        if (ds == null) return;

        JdbcTemplate jdbc = new JdbcTemplate(ds);
        checkReportErrors(jdbc);
        checkProcedureLogErrors(jdbc);
    }

    private void checkReportErrors(JdbcTemplate jdbc) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT report_id, status, error_message, created_at " +
                "FROM report_generation_log " +
                "WHERE status = 'ERROR' AND created_at > NOW() - INTERVAL 15 MINUTE");
        if (!rows.isEmpty()) {
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.RNA).category("REPORT_ERROR").type(AlertType.CRITICAL)
                    .title("RNA report generation errors")
                    .message(rows.size() + " report(s) failed in last 15m")
                    .payload(Map.of("samples", rows)).build());
        }
    }

    private void checkProcedureLogErrors(JdbcTemplate jdbc) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT proc_name, error_message, logged_at " +
                "FROM data_prep_procedure_log " +
                "WHERE log_level = 'ERROR' AND logged_at > NOW() - INTERVAL 15 MINUTE");
        if (!rows.isEmpty()) {
            dispatcher.dispatch(AlertEvent.builder()
                    .module(ModuleType.RNA).category("PROC_ERROR").type(AlertType.CRITICAL)
                    .title("RNA data-prep procedure errors")
                    .message(rows.size() + " procedure error(s) in last 15m")
                    .payload(Map.of("samples", rows)).build());
        }
    }
}
