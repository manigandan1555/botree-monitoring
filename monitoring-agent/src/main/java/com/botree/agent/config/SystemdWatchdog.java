package com.botree.agent.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** systemd integration: READY=1 on startup, WATCHDOG=1 every 10s. */
@Component
public class SystemdWatchdog {

    @Scheduled(initialDelay = 5000, fixedRate = Long.MAX_VALUE)
    public void notifyReady() { sendNotify("READY=1"); }

    @Scheduled(fixedRate = 10000)
    public void sendHeartbeat() { sendNotify("WATCHDOG=1"); }

    private void sendNotify(String message) {
        try {
            new ProcessBuilder("systemd-notify", message).inheritIO().start();
        } catch (IOException e) {
            System.err.println("Failed to send systemd notify: " + e.getMessage());
        }
    }
}
