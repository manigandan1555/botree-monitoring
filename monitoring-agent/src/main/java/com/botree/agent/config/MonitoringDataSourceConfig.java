package com.botree.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;

/**
 * Datasource pointing at the shared monitoring/metrics DB.
 * Agent writes metrics + alert events here and pulls its config from here.
 */
@Configuration
public class MonitoringDataSourceConfig {

    @Bean(name = "monitoringDataSource")
    @ConfigurationProperties(prefix = "monitoring.datasource")
    public DataSource monitoringDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "monitoringJdbc")
    public NamedParameterJdbcTemplate monitoringJdbc(DataSource monitoringDataSource) {
        return new NamedParameterJdbcTemplate(monitoringDataSource);
    }
}
