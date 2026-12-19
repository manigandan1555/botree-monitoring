package com.botree.admin.query;

import com.botree.common.query.XmlQueryLoader;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * ADMIN-side SQL query loader + runner. Separate from the agent — admin and
 * agent never share query files.
 *
 * Loads from {@code admin.query.location} (default
 * {@code monitoring-admin/config/queries}) and supports the same
 * {@code queries-&lt;code&gt;.xml} override pattern, driven by {@code admin.default-client-code}
 * (usually empty; overrides are more useful on the agent side).
 *
 * Use {@link #get(String)} if you just want the SQL string, or the helper
 * {@code query*()} methods to run it against admin's JdbcTemplate.
 */
@Service
@RequiredArgsConstructor
public class AdminQueryService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    @Value("${admin.query.location:config/admin/queries}")
    private String queryLocation;

    @Value("${admin.default-client-code:}")
    private String clientCode;

    private Map<String, String> queries = Map.of();

    @PostConstruct
    public void init() { this.queries = XmlQueryLoader.load(queryLocation, clientCode); }

    public String get(String queryName) { return queries.get(queryName); }

    public boolean has(String queryName) { return queries.containsKey(queryName); }

    // ---------- convenience runners ----------

    public List<Map<String, Object>> list(String queryName, Object... args) {
        return jdbc.queryForList(sql(queryName), args);
    }

    public List<Map<String, Object>> listNamed(String queryName, Map<String, ?> params) {
        return namedJdbc.queryForList(sql(queryName), params);
    }

    public <T> List<T> query(String queryName, RowMapper<T> mapper, Object... args) {
        return jdbc.query(sql(queryName), mapper, args);
    }

    private String sql(String queryName) {
        String s = queries.get(queryName);
        if (s == null) throw new IllegalArgumentException("unknown admin query: " + queryName);
        return s;
    }
}
