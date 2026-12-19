package com.botree.admin.controller;

import com.botree.admin.entity.Server;
import com.botree.admin.repository.ServerRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Traffic-light status for each monitored agent, based on last_heartbeat age. */
@RestController
@RequestMapping("/api/v1/health/agents")
@RequiredArgsConstructor
public class AgentHealthController {

    private final ServerRepo servers;
    private final AccessScopeService scope;

    @Value("${health.agent.warn-minutes:3}")  private int warnMin;
    @Value("${health.agent.down-minutes:10}") private int downMin;

    @GetMapping
    @PreAuthorize("@perm.has('SERVER_VIEW')")
    public List<Map<String, Object>> list() {
        var s = scope.currentScope();
        List<Server> all = servers.findAll();
        return all.stream()
                .filter(sv -> s.isSeeAllClients() || true /* project scope check omitted */)
                .map(this::toView).toList();
    }

    private Map<String, Object> toView(Server sv) {
        LocalDateTime hb = sv.getLastHeartbeat();
        String state;
        Long ageSec = hb == null ? null : Duration.between(hb, LocalDateTime.now()).toSeconds();
        if (hb == null)                     state = "UNKNOWN";
        else if (ageSec < warnMin * 60L)    state = "UP";
        else if (ageSec < downMin * 60L)    state = "WARN";
        else                                 state = "DOWN";
        return Map.of(
                "id", sv.getId(),
                "agentId", sv.getAgentId(),
                "hostname", sv.getHostname(),
                "environment", sv.getEnvironment(),
                "lastHeartbeat", hb,
                "ageSeconds", ageSec,
                "state", state);
    }
}
