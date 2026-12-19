package com.botree.agent.repository;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Multi-datasource JDBC wrapper used by agent monitors. Each per-module
 * template is initialized only when the matching datasource bean is present
 * on this host — a DMS-only install gets {@code dmsJdbc} wired and
 * {@code sfaJdbc}/{@code rnaJdbc} stay null, so callers must guard with
 * {@link #hasDms()}/{@link #hasSfa()}/{@link #hasRna()}.
 */
@Repository
@RequiredArgsConstructor
public class AgentDaoRepository {

    private final @Qualifier("dmsDataSource") ObjectProvider<DataSource> dmsDs;
    private final @Qualifier("sfaDataSource") ObjectProvider<DataSource> sfaDs;
    private final @Qualifier("rnaDataSource") ObjectProvider<DataSource> rnaDs;

    private JdbcTemplate dmsJdbc;
    private NamedParameterJdbcTemplate dmsNamed;
    private JdbcTemplate sfaJdbc;
    private NamedParameterJdbcTemplate sfaNamed;
    private JdbcTemplate rnaJdbc;
    private NamedParameterJdbcTemplate rnaNamed;

    @PostConstruct
    void init() {
        DataSource d = dmsDs.getIfAvailable();
        if (d != null) { dmsJdbc = new JdbcTemplate(d); dmsNamed = new NamedParameterJdbcTemplate(d); }
        DataSource s = sfaDs.getIfAvailable();
        if (s != null) { sfaJdbc = new JdbcTemplate(s); sfaNamed = new NamedParameterJdbcTemplate(s); }
        DataSource r = rnaDs.getIfAvailable();
        if (r != null) { rnaJdbc = new JdbcTemplate(r); rnaNamed = new NamedParameterJdbcTemplate(r); }
    }

    public boolean hasDms() { return dmsJdbc != null; }
    public boolean hasSfa() { return sfaJdbc != null; }
    public boolean hasRna() { return rnaJdbc != null; }

    // ---------- DMS ----------
    public void execute(final String sql) { dmsJdbc.execute(sql); }
    public int delete(final String sql, final Object... params) { return dmsJdbc.update(sql, params); }
    public int update(final String sql, final Object... params) { return dmsJdbc.update(sql, params); }

    @SuppressWarnings("rawtypes")
    public void saveOrUpdate(final String query, final List list) {
        SqlParameterSource[] batch = SqlParameterSourceUtils.createBatch(list.toArray());
        dmsNamed.batchUpdate(query, batch);
    }
    @SuppressWarnings("rawtypes")
    @Transactional public void bulkInsert(final String query, final List list) { saveOrUpdate(query, list); }
    @SuppressWarnings("rawtypes")
    @Transactional public void updateStatus(final String query, final List list) { saveOrUpdate(query, list); }
    public void updateStatus(final String query, final Map<String, Object>[] arr) { saveOrUpdate(query, Arrays.asList(arr)); }

    public List<Map<String, Object>> queryForList(final String sql, final Object... params) { return dmsJdbc.queryForList(sql, params); }
    public <T> List<T> queryForList(final String query, final Class<T> clazz) { return dmsJdbc.queryForList(query, clazz); }
    public <T> List<T> queryForList(final String query, final MapSqlParameterSource params, final Class<T> clazz) { return dmsNamed.queryForList(query, params, clazz); }

    public <T> T queryForObject(final String sql, final Class<T> clazz, final Object... params) { return dmsJdbc.queryForObject(sql, clazz, params); }
    public <T> T queryForObject(final String sql, final Map<String, Object> params, final Class<T> type) { return dmsNamed.queryForObject(sql, params, type); }
    public <T> T queryForObjectClass(final String sql, final Map<String, Object> params, final Class<T> clazz) {
        return dmsNamed.queryForObject(sql, params, new BeanPropertyRowMapper<>(clazz));
    }
    public <T> T queryForObjectWithRowMapper(final String sql, final Class<T> clazz, final Object... params) {
        List<T> list = dmsJdbc.query(sql, new BeanPropertyRowMapper<>(clazz), params);
        return list.isEmpty() ? null : list.get(0);
    }
    public <T> List<T> query(final String sql, final Class<T> clazz, final Object... params) {
        return dmsJdbc.query(sql, new BeanPropertyRowMapper<>(clazz), params);
    }
    @Transactional public void updateWithParams(final String sql, final Map<String, Object> data) { dmsNamed.update(sql, data); }
    public void mysqlBatchUpdateList(final String sql, final List<Object[]> data) { dmsJdbc.batchUpdate(sql, data); }
    public int getCount(String sql, Map<String, Object> conditions) {
        Integer c = dmsNamed.queryForObject(sql, conditions, Integer.class);
        return c == null ? 0 : c;
    }

    // ---------- RNA (formerly "secondary") ----------
    public void executeSec(final String sql) { rnaJdbc.execute(sql); }
    public List<Map<String, Object>> queryForListSecondary(final String sql, final Object... params) { return rnaJdbc.queryForList(sql, params); }
    public List<Map<String, Object>> queryForListWithNamedParamsSecondary(final String sql, final Map<String, Object> params) { return rnaNamed.queryForList(sql, params); }
    public <T> List<T> queryForListSecondary(final String sql, final Map<String, Object> params, final Class<T> type) { return rnaNamed.queryForList(sql, params, type); }
    public <T> List<T> queryForListSecondary(final String sql, final Class<T> clazz, final Object... params) { return rnaJdbc.queryForList(sql, clazz, params); }
    public Map<String, Object> queryForMapSecondary(final String sql, final Object... params) { return rnaJdbc.queryForMap(sql, params); }
    public <T> T queryForObjectSecondary(final String sql, final Map<String, Object> params, final Class<T> type) { return rnaNamed.queryForObject(sql, params, type); }
    public <T> T queryForSecondaryObjectClass(final String sql, final Map<String, Object> params, final Class<T> clazz) {
        return rnaNamed.queryForObject(sql, params, new BeanPropertyRowMapper<>(clazz));
    }
    public <T> List<T> querySecondary(final String sql, final Class<T> clazz, final Object... params) {
        return rnaJdbc.query(sql, new BeanPropertyRowMapper<>(clazz), params);
    }
    public <T> List<T> querySecondary(final String sql, final Map<String, Object> params, final Class<T> clazz) {
        return rnaNamed.query(sql, params, new BeanPropertyRowMapper<>(clazz));
    }
    public int getSecCount(String sql, Map<String, Object> conditions) {
        Integer c = rnaNamed.queryForObject(sql, conditions, Integer.class);
        return c == null ? 0 : c;
    }
    @SuppressWarnings("rawtypes")
    @Transactional public void bulkSecInsert(final String query, final List list) {
        SqlParameterSource[] batch = SqlParameterSourceUtils.createBatch(list.toArray());
        rnaNamed.batchUpdate(query, batch);
    }

    // ---------- SFA ----------
    public <T> List<T> queryForListSFA(final String sql, final Map<String, Object> params, final Class<T> type) { return sfaNamed.queryForList(sql, params, type); }
    public List<Map<String, Object>> queryForListSFA(final String sql, final Object... params) { return sfaJdbc.queryForList(sql, params); }
    public List<Map<String, Object>> queryForListWithNamedParamsSFA(final String sql, final Map<String, Object> params) { return sfaNamed.queryForList(sql, params); }
    public <T> List<T> queryForListSFA(final String sql, final Class<T> clazz, final Object... params) { return sfaJdbc.queryForList(sql, clazz, params); }
    public Map<String, Object> queryForMapSFA(final String sql, final Object... params) { return sfaJdbc.queryForMap(sql, params); }
    public <T> T queryForObjectSFA(final String sql, final Map<String, Object> params, final Class<T> type) { return sfaNamed.queryForObject(sql, params, type); }
    public <T> T queryForSFAObjectClass(final String sql, final Map<String, Object> params, final Class<T> clazz) {
        return sfaNamed.queryForObject(sql, params, new BeanPropertyRowMapper<>(clazz));
    }
    public <T> List<T> querySFA(final String sql, final Class<T> clazz, final Object... params) {
        return sfaJdbc.query(sql, new BeanPropertyRowMapper<>(clazz), params);
    }
    public <T> List<T> querySFA(final String sql, final Map<String, Object> params, final Class<T> clazz) {
        return sfaNamed.query(sql, params, new BeanPropertyRowMapper<>(clazz));
    }
    public int getSFACount(String sql, Map<String, Object> conditions) {
        Integer c = sfaNamed.queryForObject(sql, conditions, Integer.class);
        return c == null ? 0 : c;
    }
    @SuppressWarnings("rawtypes")
    public void saveSFAOrUpdate(final String query, final List list) {
        SqlParameterSource[] batch = SqlParameterSourceUtils.createBatch(list.toArray());
        sfaNamed.batchUpdate(query, batch);
    }
}
