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
 * One-shot mobile bootstrap. Called once at app launch; aggregates everything
 * the home screens need so the mobile doesn't fire 5+ parallel calls:
 * <ul>
 *   <li>Signed-in user + roles.</li>
 *   <li>Scope — clients + projects the user can see (used for the scope switcher).</li>
 *   <li>Open counts per client + per project — drives the "22 OPEN" chips
 *       without additional round trips.</li>
 *   <li>Unread count for the badge on the Feed tab.</li>
 *   <li>Channels + screens — static config needed to render the admin surface.</li>
 * </ul>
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
    private final AlertReadRepo reads;

    @GetMapping("/api/v1/bootstrap")
    public Map<String, Object> bootstrap() {
        var s = scope.currentScope();
        var u = users.findById(s.getUserId()).orElseThrow();

        List<Client>  accessibleClients  = clients.findAllById(s.getClientIds());
        List<Project> accessibleProjects = projects.findAllById(s.getProjectIds());
        List<Screen>  allScreens         = screens.findAll();
        List<AlertChannelConfig> chans = s.getClientIds().isEmpty() ? List.of()
                : s.getClientIds().stream()
                    .flatMap(id -> channels.findByClientId(id).stream()).toList();

        // Open counts — two bulk GROUP BY queries, zero per-row iteration.
        Map<Long, long[]> openPerClient  = new HashMap<>(); // [open, critical]
        Map<Long, long[]> openPerProject = new HashMap<>();
        long totalOpen = 0;
        long totalCritical = 0;

        if (!s.getClientIds().isEmpty()) {
            for (Object[] row : alerts.countOpenPerClient(s.getClientIds())) {
                if (row == null || row.length < 3 || row[0] == null) continue;
                long open = row[1] == null ? 0 : ((Number) row[1]).longValue();
                long crit = row[2] == null ? 0 : ((Number) row[2]).longValue();
                openPerClient.put(((Number) row[0]).longValue(), new long[]{open, crit});
                totalOpen     += open;
                totalCritical += crit;
            }
            for (Object[] row : alerts.countOpenPerProject(s.getClientIds())) {
                if (row == null || row.length < 3 || row[0] == null) continue;
                long open = row[1] == null ? 0 : ((Number) row[1]).longValue();
                long crit = row[2] == null ? 0 : ((Number) row[2]).longValue();
                openPerProject.put(((Number) row[0]).longValue(), new long[]{open, crit});
            }
        }

        // Unread badge for the Feed tab.
        long unread = s.getClientIds().isEmpty() ? 0
                : reads.countUnreadForScope(s.getUserId(), s.getClientIds(),
                        s.getProjectIds().isEmpty() ? null : s.getProjectIds());

        Map<String, Object> out = new HashMap<>();
        out.put("user", Map.of(
                "id", u.getId(),
                "username", u.getUsername(),
                "email",    u.getEmail()    == null ? "" : u.getEmail(),
                "fullName", u.getFullName() == null ? "" : u.getFullName()));
        out.put("roles", s.getRoles());
        out.put("seeAllClients", s.isSeeAllClients());
        out.put("canViewDetailedAlerts", s.isCanViewDetailedAlerts());
        out.put("clients",  accessibleClients);
        out.put("projects", accessibleProjects);
        out.put("screens",  allScreens);
        out.put("channels", chans);
        out.put("unreadCount", unread);
        out.put("openByClient",  toCountMap(openPerClient));
        out.put("openByProject", toCountMap(openPerProject));
        out.put("totals", Map.of(
                "openAcrossScope",     totalOpen,
                "criticalAcrossScope", totalCritical));
        out.put("generatedAt", java.time.OffsetDateTime.now().toString());
        return out;
    }

    /** `{id: {open, critical}}` — mobile indexes by id for quick lookup. */
    private Map<Long, Map<String, Long>> toCountMap(Map<Long, long[]> src) {
        Map<Long, Map<String, Long>> out = new HashMap<>();
        src.forEach((id, arr) -> out.put(id, Map.of("open", arr[0], "critical", arr[1])));
        return out;
    }
}
