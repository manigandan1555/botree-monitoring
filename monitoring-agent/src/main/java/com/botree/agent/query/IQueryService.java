package com.botree.agent.query;

/** Looks up a named SQL query loaded from XML. */
public interface IQueryService {
    String get(String queryName);
}
