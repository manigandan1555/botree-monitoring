package com.botree.admin.controller;

import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Operations dashboard. Returns pre-aggregated counts for the given window so
 * mobile / web clients can render charts without pulling the whole feed.
 *
 * All queries are scope-filtered via {@link AccessScopeService}; a user only
 * ever sees numbers for clients / projects they have access to. Dates default
 * to "last 7 days" if omitted.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final NamedParameterJdbcTemplate jdbc;
    private final AccessScopeService scope;

    @GetMapping
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> dashboard(@RequestParam(required = false) Long clientId,
                                          @RequestParam(required = false) Long projectId,
                                          @RequestParam(required = false) LocalDateTime from,
                                          @RequestParam(required = false) LocalDateTime until) {
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) return empty(from, until);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime to  = until == null ? now : until;
        LocalDateTime fr  = from  == null ? to.minusDays(7) : from;

        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("clientIds", s.getClientIds())
                .addValue("projectIds", s.getProjectIds().isEmpty() ? null : s.getProjectIds())
                .addValue("from", fr)
                .addValue("until", to);

        String scopeSql = """
            FROM bt_alert_event a
            WHERE a.client_id IN (:clientIds)
              AND (:projectIds IS NULL OR a.project_id IN (:projectIds))
              AND a.deleted_at IS NULL
              AND a.created_at >= :from
              AND a.created_at <  :until
        """;

        // ---- totals by status + severity ----
        Map<String, Object> totals = jdbc.queryForObject(
                "SELECT COUNT(*) AS all_count, " +
                " SUM(CASE WHEN status='OPEN' THEN 1 ELSE 0 END)      AS open_count, " +
                " SUM(CASE WHEN status='ACKED' THEN 1 ELSE 0 END)     AS acked_count, " +
                " SUM(CASE WHEN status='RESOLVED' THEN 1 ELSE 0 END)  AS resolved_count, " +
                " SUM(CASE WHEN status='DISMISSED' THEN 1 ELSE 0 END) AS dismissed_count, " +
                " SUM(CASE WHEN alert_type='CRITICAL' THEN 1 ELSE 0 END) AS critical_count, " +
                " SUM(CASE WHEN alert_type='WARNING'  THEN 1 ELSE 0 END) AS warning_count, " +
                " SUM(CASE WHEN alert_type='INFO'     THEN 1 ELSE 0 END) AS info_count " +
                scopeSql, p, (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("all",       rs.getLong("all_count"));
                    m.put("open",      rs.getLong("open_count"));
                    m.put("acked",     rs.getLong("acked_count"));
                    m.put("resolved",  rs.getLong("resolved_count"));
                    m.put("dismissed", rs.getLong("dismissed_count"));
                    m.put("critical",  rs.getLong("critical_count"));
                    m.put("warning",   rs.getLong("warning_count"));
                    m.put("info",      rs.getLong("info_count"));
                    return m;
                });

        // ---- by module ----
        Map<String, Long> byModule = new LinkedHashMap<>();
        jdbc.query("SELECT COALESCE(module_type,'UNKNOWN') m, COUNT(*) c " + scopeSql + " GROUP BY m", p,
                rs -> { byModule.put(rs.getString("m"), rs.getLong("c")); });

        // ---- by category ----
        List<Map<String, Object>> byCategory = jdbc.query(
                "SELECT category, COUNT(*) c " + scopeSql + " GROUP BY category ORDER BY c DESC LIMIT 10", p,
                (rs, i) -> Map.of("category", rs.getString("category"), "count", rs.getLong("c")));

        // ---- MTTR / MTTA (seconds, rows where the transition happened) ----
        Map<String, Object> timing = jdbc.queryForObject(
                "SELECT " +
                "  AVG(TIMESTAMPDIFF(SECOND, a.created_at, a.acked_at))    AS mtta_sec, " +
                "  AVG(TIMESTAMPDIFF(SECOND, a.created_at, a.resolved_at)) AS mttr_sec " +
                scopeSql, p, (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    double mtta = rs.getDouble("mtta_sec"); if (rs.wasNull()) mtta = 0;
                    double mttr = rs.getDouble("mttr_sec"); if (rs.wasNull()) mttr = 0;
                    m.put("mttaSeconds", Math.round(mtta));
                    m.put("mttrSeconds", Math.round(mttr));
                    return m;
                });

        // ---- daily timeline ----
        List<Map<String, Object>> timeline = jdbc.query(
                "SELECT DATE(a.created_at) d, " +
                " SUM(CASE WHEN alert_type='CRITICAL' THEN 1 ELSE 0 END) crit, " +
                " SUM(CASE WHEN alert_type='WARNING'  THEN 1 ELSE 0 END) warn, " +
                " SUM(CASE WHEN alert_type='INFO'     THEN 1 ELSE 0 END) info, " +
                " COUNT(*) total " + scopeSql + " GROUP BY d ORDER BY d", p,
                (rs, i) -> Map.of(
                        "date",     rs.getDate("d").toString(),
                        "critical", rs.getLong("crit"),
                        "warning",  rs.getLong("warn"),
                        "info",     rs.getLong("info"),
                        "total",    rs.getLong("total")));

        // ---- top noisy rules ----
        List<Map<String, Object>> topRules = jdbc.query(
                "SELECT a.rule_id, COUNT(*) c " + scopeSql +
                " AND a.rule_id IS NOT NULL GROUP BY a.rule_id ORDER BY c DESC LIMIT 10", p,
                (rs, i) -> Map.of("ruleId", rs.getLong("rule_id"), "count", rs.getLong("c")));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("scope",     Map.of("clientIds", s.getClientIds(), "projectIds", s.getProjectIds()));
        out.put("period",    Map.of("from", fr, "until", to));
        out.put("totals",    totals);
        out.put("byModule",  byModule);
        out.put("byCategory", byCategory);
        out.put("timing",    timing);
        out.put("timeline",  timeline);
        out.put("topNoisyRules", topRules);
        return out;
    }

    private Map<String, Object> empty(LocalDateTime from, LocalDateTime until) {
        return Map.of("scope", Map.of("clientIds", List.of(), "projectIds", List.of()),
                "period",   Map.of("from", from, "until", until),
                "totals",   Map.of("all", 0, "open", 0, "acked", 0, "resolved", 0, "dismissed", 0,
                                   "critical", 0, "warning", 0, "info", 0),
                "byModule", Map.of(),
                "byCategory", List.of(),
                "timing",   Map.of("mttaSeconds", 0, "mttrSeconds", 0),
                "timeline", List.of(),
                "topNoisyRules", List.of());
    }
}
