package com.botree.common.query;

import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import java.util.List;

@XmlRootElement(name = "queries")
public class QueriesDTO {
    private List<QueryDTO> queries;

    @XmlElement(name = "query", type = QueryDTO.class)
    public List<QueryDTO> getQueries() { return queries; }
    public void setQueries(List<QueryDTO> queries) { this.queries = queries; }
}
