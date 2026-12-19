package com.botree.agent.monitor.common;

import com.botree.agent.model.ModuleType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

/**
 * Wires whichever legacy per-module datasources exist on this host into the
 * generic DB health probe. Missing beans are silently skipped — so a host
 * running only DMS has only a DMS target.
 */
@Configuration
public class MonitoredTargetsConfig {

    @Bean
    public List<DbHealthMonitor.MonitoredTarget> monitoredTargets(
            @Qualifier("sfaDataSource") ObjectProvider<DataSource> sfa,
            @Qualifier("dmsDataSource") ObjectProvider<DataSource> dms,
            @Qualifier("rnaDataSource") ObjectProvider<DataSource> rna) {
        List<DbHealthMonitor.MonitoredTarget> out = new ArrayList<>();
        sfa.ifAvailable(ds -> out.add(new DbHealthMonitor.MonitoredTarget(ModuleType.SFA, ds, 5)));
        dms.ifAvailable(ds -> out.add(new DbHealthMonitor.MonitoredTarget(ModuleType.DMS, ds, 5)));
        rna.ifAvailable(ds -> out.add(new DbHealthMonitor.MonitoredTarget(ModuleType.RNA, ds, 5)));
        return out;
    }
}
