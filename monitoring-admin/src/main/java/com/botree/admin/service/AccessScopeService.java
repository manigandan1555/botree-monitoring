package com.botree.admin.service;

import com.botree.admin.entity.AppUser;
import com.botree.admin.entity.Project;
import com.botree.admin.entity.Role;
import com.botree.admin.entity.UserClientAccess;
import com.botree.admin.entity.UserProjectAccess;
import com.botree.admin.repository.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Resolves the caller's effective scope (which clients + projects they can see).
 *
 * Grant model — a user can be mapped to many projects across many clients:
 *   - bt_user_client_access  grants ALL projects of that client (blanket)
 *   - bt_user_project_access grants SPECIFIC projects (additive — can cross
 *     clients, no blanket client row needed)
 *
 * Default dashboard behaviour = UNION across every granted project.
 * Filters ({@code ?clientId=}, {@code ?projectId=}) narrow; they never widen.
 */
@Service
@RequiredArgsConstructor
public class AccessScopeService {

    private final AppUserRepo users;
    private final UserClientAccessRepo clientAccess;
    private final UserProjectAccessRepo projectAccess;
    private final ClientRepo clients;
    private final ProjectRepo projects;

    @Data
    public static class Scope {
        private Long userId;
        private boolean seeAllClients;
        private boolean canViewDetailedAlerts;
        private List<Long> clientIds;
        private List<Long> projectIds;
        private Set<String> roles;
    }

    public Scope currentScope() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null) throw new IllegalStateException("unauthenticated");
        Long userId = Long.valueOf(a.getName());
        AppUser u = users.findById(userId).orElseThrow();

        Scope s = new Scope();
        s.setUserId(userId);
        s.setRoles(u.getRoles().stream().map(Role::getCode).collect(Collectors.toSet()));
        s.setSeeAllClients(u.getRoles().stream().anyMatch(Role::isSeeAllClients));

        if (s.isSeeAllClients()) {
            s.setClientIds(clients.findAll().stream().map(c -> c.getId()).toList());
            s.setProjectIds(projects.findAll().stream().map(p -> p.getId()).toList());
            s.setCanViewDetailedAlerts(true);
            return s;
        }

        Set<Long> clientIds  = new LinkedHashSet<>();
        Set<Long> projectIds = new LinkedHashSet<>();

        // 1. blanket client grants → all projects of those clients
        List<UserClientAccess> blanket = clientAccess.findByUserId(userId);
        blanket.forEach(uca -> clientIds.add(uca.getClientId()));
        s.setCanViewDetailedAlerts(blanket.stream().anyMatch(UserClientAccess::isCanViewAlerts));
        if (!clientIds.isEmpty()) {
            projects.findAll().stream()
                    .filter(p -> clientIds.contains(p.getClientId()))
                    .forEach(p -> projectIds.add(p.getId()));
        }

        // 2. explicit project grants may cross clients without any blanket row
        List<UserProjectAccess> explicit = projectAccess.findByUserId(userId);
        if (!explicit.isEmpty()) {
            Map<Long, Project> byId = projects.findAllById(
                    explicit.stream().map(UserProjectAccess::getProjectId).toList()
            ).stream().collect(Collectors.toMap(Project::getId, p -> p));
            for (UserProjectAccess upa : explicit) {
                Project p = byId.get(upa.getProjectId());
                if (p == null) continue;
                projectIds.add(p.getId());
                clientIds.add(p.getClientId());
                if (upa.isCanViewAlerts()) s.setCanViewDetailedAlerts(true);
            }
        }

        s.setClientIds(new ArrayList<>(clientIds));
        s.setProjectIds(new ArrayList<>(projectIds));
        return s;
    }

    /**
     * Narrow a scope by optional clientId/projectId filters:
     *   - omit both -> full aggregated scope (all mapped projects)
     *   - clientId only -> only accessible projects of that client
     *   - projectId only -> only that project (owner client inferred)
     *   - both -> validates project belongs to client; mismatch = empty
     * Unknown ids collapse to empty — a caller cannot widen access via filters.
     */
    public Scope filterScope(Scope s, Long clientId, Long projectId) {
        Scope out = new Scope();
        out.setUserId(s.getUserId());
        out.setRoles(s.getRoles());
        out.setSeeAllClients(s.isSeeAllClients());
        out.setCanViewDetailedAlerts(s.isCanViewDetailedAlerts());

        if (clientId == null && projectId == null) {
            out.setClientIds(s.getClientIds());
            out.setProjectIds(s.getProjectIds());
            return out;
        }

        if (projectId != null) {
            if (!s.isSeeAllClients() && !s.getProjectIds().contains(projectId)) return empty(out);
            Project p = projects.findById(projectId).orElse(null);
            if (p == null) return empty(out);
            if (clientId != null && !clientId.equals(p.getClientId())) return empty(out);
            out.setClientIds(List.of(p.getClientId()));
            out.setProjectIds(List.of(projectId));
            return out;
        }

        // clientId only
        if (!s.isSeeAllClients() && !s.getClientIds().contains(clientId)) return empty(out);
        List<Long> pids = projects.findByClientId(clientId).stream()
                .map(p -> p.getId())
                .filter(id -> s.isSeeAllClients() || s.getProjectIds().contains(id))
                .toList();
        out.setClientIds(List.of(clientId));
        out.setProjectIds(pids);
        return out;
    }

    private Scope empty(Scope template) {
        template.setClientIds(List.of());
        template.setProjectIds(List.of());
        return template;
    }
}
