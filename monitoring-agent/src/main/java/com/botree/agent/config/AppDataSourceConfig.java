package com.botree.agent.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Per-module target datasources. Each bean is only created when the matching
 * URL property is set, so a client running only one of SFA/DMS/RNA ends up
 * with only that bean and the other monitors silently no-op via ObjectProvider.
 */
@Configuration
public class AppDataSourceConfig {

    @Bean(name = "sfaDataSource")
    @ConditionalOnProperty(name = "sfa.datasource.url")
    @ConfigurationProperties(prefix = "sfa.datasource")
    public DataSource sfaDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "dmsDataSource")
    @ConditionalOnProperty(name = "dms.datasource.url")
    @ConfigurationProperties(prefix = "dms.datasource")
    public DataSource dmsDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "rnaDataSource")
    @ConditionalOnProperty(name = "rna.datasource.url")
    @ConfigurationProperties(prefix = "rna.datasource")
    public DataSource rnaDataSource() {
        return DataSourceBuilder.create().build();
    }
}
