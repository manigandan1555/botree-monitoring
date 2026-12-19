package com.botree.common.query;

import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "query")
public class QueryDTO {
    private String name;
    private String query;

    @XmlElement(name = "name")
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    @XmlElement(name = "query")
    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }
}
