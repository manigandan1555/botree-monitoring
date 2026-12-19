package com.botree.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Non-rule-matched alerts fall back to these channels. Override in yml:
 * <pre>
 * dispatcher:
 *   default-channels: [EMAIL, TEAMS]
 *   throw-on-missing-rule: false
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "dispatcher")
public class DispatcherProperties {
    private List<String> defaultChannels = List.of("EMAIL", "TEAMS");
}
