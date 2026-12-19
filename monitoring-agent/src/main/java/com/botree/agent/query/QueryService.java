package com.botree.agent.query;

import com.botree.common.query.XmlQueryLoader;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Agent SQL query loader. Reads XML from the GLOBAL config tree at
 * {@code config/agent/queries/} by default, with company-code folder-based
 * overrides under {@code config/agent/queries/overrides/<companyCode>/}.
 */
@Service
public class QueryService implements IQueryService {

    @Value("${agent.query.location:${query.location:config/agent/queries}}")
    private String queryLocation;

    @Value("${agent.client-code:${client.code:}}")
    private String clientCode;

    private Map<String, String> queries = Map.of();

    @PostConstruct
    public void init() { this.queries = XmlQueryLoader.load(queryLocation, clientCode); }

    @Override public String get(String queryName) { return queries.get(queryName); }
}
