package com.botree.agent.configsync;

import com.botree.agent.config.AgentProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Logs the resolved per-module monitoring scope so operators can verify what runs. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentStartupReporter {

    private final AgentProperties props;
    private final AgentContext ctx;

    @EventListener(ApplicationReadyEvent.class)
    public void report() {
        log.info("==== monitoring-agent ready ====");
        log.info("  agent={}, client={}, project={}",
                props.getAgentId(), props.getClientCode(), props.getProjectCode());
        log.info("  enabled modules for this project: {}", ctx.getEnabledModules());
        log.info("  configured channels: {}", ctx.getChannels().keySet());
        log.info("  rules loaded: {}", ctx.getRules().size());
        log.info("  Monitors are per-module conditional:");
        log.info("    SfaMonitor runs only if SFA in enabled modules AND sfaDataSource bean exists");
        log.info("    DmsMonitor runs only if DMS in enabled modules AND dmsDataSource bean exists");
        log.info("    RnaMonitor runs only if RNA in enabled modules AND rnaDataSource bean exists");
        log.info("================================");
    }
}
