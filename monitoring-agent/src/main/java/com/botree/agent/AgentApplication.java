package com.botree.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Lightweight monitoring agent — one process per client/server.
 * Reads its config from the shared monitoring DB and pushes metrics/alerts back.
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class AgentApplication {
    public static void main(String[] args) {
        SpringApplication.run(AgentApplication.class, args);
    }
}
