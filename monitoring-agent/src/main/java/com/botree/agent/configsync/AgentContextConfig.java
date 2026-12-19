package com.botree.agent.configsync;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentContextConfig {
    @Bean
    public AgentContext agentContext() { return new AgentContext(); }
}
