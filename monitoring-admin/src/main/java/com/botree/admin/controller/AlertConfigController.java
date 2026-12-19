package com.botree.admin.controller;

import com.botree.admin.entity.AlertChannelConfig;
import com.botree.admin.entity.AlertRule;
import com.botree.admin.repository.AlertChannelConfigRepo;
import com.botree.admin.repository.AlertRuleRepo;
import com.botree.admin.service.AlertRuleService;
import com.botree.admin.service.ChannelConfigValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/alert-config")
@RequiredArgsConstructor
public class AlertConfigController {

    private final AlertChannelConfigRepo channels;
    private final AlertRuleRepo rules;
    private final AlertRuleService ruleService;
    private final ChannelConfigValidator channelValidator;

    @GetMapping("/channels")
    @PreAuthorize("@perm.has('ALERT_CONFIG_VIEW')")
    public List<AlertChannelConfig> channels(@RequestParam Long clientId) {
        return channels.findByClientId(clientId);
    }

    @PostMapping("/channels")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public AlertChannelConfig saveChannel(@RequestBody AlertChannelConfig c) {
        channelValidator.validate(c);
        return channels.save(c);
    }

    @GetMapping("/rules")
    @PreAuthorize("@perm.has('ALERT_CONFIG_VIEW')")
    public List<AlertRule> rules(@RequestParam Long clientId,
                                  @RequestParam(defaultValue = "true") boolean activeOnly) {
        return activeOnly ? ruleService.listActiveForClient(clientId) : rules.findByClientId(clientId);
    }

    @PostMapping("/rules")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public AlertRule saveRule(@RequestBody AlertRule r) { return ruleService.upsert(r); }

    @DeleteMapping("/rules/{id}")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public void deleteRule(@PathVariable Long id) { ruleService.softDelete(id); }
}
