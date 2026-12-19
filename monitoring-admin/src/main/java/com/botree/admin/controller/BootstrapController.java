package com.botree.admin.controller;

import com.botree.admin.entity.*;
import com.botree.admin.repository.*;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One-shot mobile bootstrap. Aggregates across every client+project the user
 * can see. The UI uses the returned clients/projects to build filter dropdowns;
 * when the user picks one, subsequent calls (/api/v1/alerts, /api/v1/metrics, etc.)
 * pass ?clientId= or ?projectId= to narrow.
 */
@RestController
@RequiredArgsConstructor
public class BootstrapController {

    private final AccessScopeService scope;
    private final AppUserRepo users;
    private final ClientRepo clients;
    private final ProjectRepo projects;
    private final ScreenRepo screens;
    private final AlertChannelConfigRepo channels;
    private final AlertEventRepo alerts;

    @GetMapping("/api/v1/bootstrap")
    public Map<String, Object> bootstrap() {
        var s = scope.currentScope();
        var u = users.findById(s.getUserId()).orElseThrow();

        List<Client> accessibleClients = clients.findAllById(s.getClientIds());
        List<Project> accessibleProjects = projects.findAllById(s.getProjectIds());
        List<Screen> allScreens = screens.findAll();
        List<AlertChannelConfig> chans = s.getClientIds().isEmpty() ? List.of()
                : s.getClientIds().stream()
                    .flatMap(id -> channels.findByClientId(id).stream()).toList();

        Map<Long, Map<String, Long>> perClient = new HashMap<>();
        Map<Long, Map<String, Long>> perProject = new HashMap<>();
        long totalCritical = 0, totalWarning = 0, totalOpen = 0, totalAll = 0;

        if (!s.getClientIds().isEmpty()) {
            var events = alerts.findRecentForScope(
                    s.getClientIds(),
                    s.getProjectIds().isEmpty() ? null : s.getProjectIds());
            for (AlertEvent e : events) {
                totalAll++;
                if ("CRITICAL".equals(e.getAlertType())) totalCritical++;
                else if ("WARNING".equals(e.getAlertType())) totalWarning++;
                if ("OPEN".equals(e.getStatus())) totalOpen++;

                perClient.computeIfAbsent(e.getClientId(), k -> new HashMap<>())
                        .merge(nvl(e.getAlertType()), 1L, Long::sum);
                if (e.getProjectId() != null) {
                    perProject.computeIfAbsent(e.getProjectId(), k -> new HashMap<>())
                            .merge(nvl(e.getAlertType()), 1L, Long::sum);
                }
            }
        }

        return Map.of(
                "user", Map.of("id", u.getId(), "username", u.getUsername(),
                               "email", u.getEmail(), "fullName", u.getFullName()),
                "roles", s.getRoles(),
                "seeAllClients", s.isSeeAllClients(),
                "clients", accessibleClients,
                "projects", accessibleProjects,
                "screens", allScreens,
                "channels", chans,
                "alertSummary", Map.of(
                        "total", totalAll, "critical", totalCritical,
                        "warning", totalWarning, "open", totalOpen,
                        "perClient", perClient,
                        "perProject", perProject),
                "generatedAt", java.time.LocalDateTime.now());
    }

    private String nvl(String s) { return s == null ? "UNKNOWN" : s; }
}
