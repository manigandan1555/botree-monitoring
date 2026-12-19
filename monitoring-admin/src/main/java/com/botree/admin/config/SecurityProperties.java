package com.botree.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Externalises every security-relevant string (no hardcoded paths or roles).
 *
 * Override in application.yml:
 * <pre>
 * security:
 *   public-paths:
 *     - /api/v1/auth/login
 *     - /api/v1/auth/refresh
 *     - /actuator/health
 *   agent-role: AGENT
 *   agent-paths:
 *     - /api/internal/**
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "security")
public class SecurityProperties {
    private List<String> publicPaths = new ArrayList<>();
    private List<String> agentPaths = new ArrayList<>();
    private String agentRole = "AGENT";
    private String agentKeyHeader = "X-Agent-Key";
    private String agentKey;
    private String jwtHeader = "Authorization";
    private String jwtPrefix = "Bearer ";

    private Cors cors = new Cors();
    @Data public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();
        private List<String> allowedMethods = List.of("GET","POST","PUT","DELETE","PATCH","OPTIONS");
        private List<String> allowedHeaders = List.of("*");
        private boolean allowCredentials = true;
        private long maxAge = 3600;
    }
}
