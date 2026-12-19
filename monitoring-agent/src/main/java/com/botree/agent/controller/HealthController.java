package com.botree.agent.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Slf4j
public class HealthController {

    @Autowired(required = false)
    BuildProperties buildProperties;

    @GetMapping("/version")
    public Map<String, Object> version() {
        if (buildProperties == null) {
            return Map.of("status", "UP");
        }
        return Map.of(
                "group", buildProperties.getGroup(),
                "name", buildProperties.getName(),
                "version", buildProperties.getVersion(),
                "status", "UP",
                "time", buildProperties.getTime().toString()
        );
    }

    @GetMapping("/heap")
    public Map<String, Object> heap() {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory();
        long free = rt.freeMemory();
        long used = total - free;
        long max = rt.maxMemory();

        return Map.of(
                "usedBytes", used,
                "maxBytes", max,
                "usedMB", used / (1024 * 1024),
                "maxMB",  max / (1024 * 1024),
                "percent", (used * 100.0) / max
        );
    }
}
