package com.botree.admin.controller;

import com.botree.admin.entity.AppModule;
import com.botree.admin.entity.Project;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.AppModuleRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.UserClientAccessRepo;
import com.botree.admin.repository.UserProjectAccessRepo;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.service.AccessScopeService;
import com.botree.admin.service.AppModuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectRepo projects;
    private final AppModuleRepo modules;
    private final AppModuleService moduleService;
    private final AccessScopeService scope;
    private final AlertEventRepo alertRepo;
    private final UserProjectAccessRepo projectAccess;
    private final UserClientAccessRepo clientAccess;
    private final AppUserRepo usersRepo;

    @GetMapping
    @PreAuthorize("@perm.has('PROJECT_VIEW')")
    public List<Project> list(@RequestParam(required = false) Long clientId,
                               @RequestParam(defaultValue = "false") boolean includeDeleted) {
        var s = scope.filterScope(scope.currentScope(), clientId, null);
        if (s.getProjectIds().isEmpty()) return List.of();
        var all = projects.findAllById(s.getProjectIds());
        return includeDeleted ? all : all.stream().filter(p -> p.getDeletedAt() == null).toList();
    }

    /** Projects grouped by client — what the mobile dropdown needs. */
    @GetMapping("/by-client")
    @PreAuthorize("@perm.has('PROJECT_VIEW')")
    public java.util.Map<Long, List<Project>> byClient() {
        var s = scope.currentScope();
        if (s.getProjectIds().isEmpty()) return java.util.Map.of();
        return projects.findAllById(s.getProjectIds()).stream()
                .collect(java.util.stream.Collectors.groupingBy(Project::getClientId));
    }

    /**
     * Projects in the caller's scope + current OPEN count + critical-OPEN count
     * for each. Lets the mobile Manage tab and scope-switcher show "22 OPEN"
     * chips without N dashboard round-trips.
     */
    @GetMapping("/with-counts")
    @PreAuthorize("@perm.has('PROJECT_VIEW')")
    public List<Map<String, Object>> listWithCounts(@RequestParam(required = false) Long clientId) {
        var s = scope.filterScope(scope.currentScope(), clientId, null);
        if (s.getProjectIds().isEmpty()) return List.of();
        var all = projects.findAllById(s.getProjectIds()).stream()
                .filter(p -> p.getDeletedAt() == null)
                .toList();
        Map<Long, long[]> perProject = new HashMap<>();
        for (Object[] row : alertRepo.countOpenPerProject(s.getClientIds())) {
            if (row == null || row.length < 3 || row[0] == null) continue;
            Long pid  = ((Number) row[0]).longValue();
            long open = row[1] == null ? 0 : ((Number) row[1]).longValue();
            long crit = row[2] == null ? 0 : ((Number) row[2]).longValue();
            perProject.put(pid, new long[]{open, crit});
        }
        // Bulk-fetch default-assignee user names so mobile doesn't need N lookups.
        var assigneeIds = all.stream()
                .map(com.botree.admin.entity.Project::getDefaultAssigneeUserId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> assigneeNames = usersRepo.findAllById(assigneeIds).stream()
                .collect(java.util.stream.Collectors.toMap(
                        u -> u.getId(),
                        u -> u.getFullName() == null ? u.getUsername() : u.getFullName()));

        return all.stream().map(pr -> {
            long[] counts = perProject.getOrDefault(pr.getId(), new long[]{0, 0});
            Map<String, Object> m = new HashMap<>();
            m.put("id",                       pr.getId());
            m.put("clientId",                 pr.getClientId());
            m.put("code",                     pr.getCode());
            m.put("name",                     pr.getName());
            m.put("logoUrl",                  pr.getLogoUrl());
            m.put("status",                   pr.getStatus());
            m.put("openCount",                counts[0]);
            m.put("criticalCount",            counts[1]);
            m.put("defaultAssigneeUserId",    pr.getDefaultAssigneeUserId());
            m.put("defaultAssigneeName",      pr.getDefaultAssigneeUserId() == null ? null
                    : assigneeNames.get(pr.getDefaultAssigneeUserId()));
            return m;
        }).toList();
    }

    @PostMapping
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public Project create(@RequestBody Project p) { return projects.save(p); }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public Project update(@PathVariable Long id, @RequestBody Project p) {
        p.setId(id); return projects.save(p);
    }

    @GetMapping("/{id}/modules")
    @PreAuthorize("@perm.has('PROJECT_VIEW')")
    public List<AppModule> modules(@PathVariable Long id) { return modules.findByProjectId(id); }

    @PostMapping("/{id}/modules")
    @PreAuthorize("@perm.has('MODULE_MANAGE')")
    public AppModule upsertModule(@PathVariable Long id, @RequestBody AppModule m) {
        m.setProjectId(id); return moduleService.save(m);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public void delete(@PathVariable Long id) {
        projects.findById(id).ifPresent(p -> {
            if (p.getDeletedAt() == null) { p.setDeletedAt(LocalDateTime.now()); projects.save(p); }
        });
    }

    /**
     * Users mapped to this project — union of explicit project-grants and the
     * project's parent-client blanket-grants. Shows name / email / phone and
     * whether each can view alerts. Used by the mobile "team" view, the
     * @mention autocomplete, and the "assign to" picker.
     */
    @GetMapping("/{id}/members")
    @PreAuthorize("@perm.has('PROJECT_VIEW')")
    public List<Map<String, Object>> members(@PathVariable Long id,
                                              @RequestParam(defaultValue = "true") boolean onlyAlertViewers) {
        var project = projects.findById(id)
                .orElseThrow(() -> new com.botree.admin.exception.ResourceNotFoundException("Project", id));
        var sc = scope.currentScope();
        if (!sc.isSeeAllClients() && !sc.getProjectIds().contains(id)) {
            throw new com.botree.admin.exception.ScopeViolationException("project out of scope");
        }

        Map<Long, Boolean> userIdsWithView = new HashMap<>(); // userId -> canViewAlerts (OR across grants)
        for (var up : projectAccess.findByProjectId(id)) {
            userIdsWithView.merge(up.getUserId(), up.isCanViewAlerts(), (a, b) -> a || b);
        }
        for (var uc : clientAccess.findByClientId(project.getClientId())) {
            userIdsWithView.merge(uc.getUserId(), uc.isCanViewAlerts(), (a, b) -> a || b);
        }
        if (userIdsWithView.isEmpty()) return List.of();

        return usersRepo.findAllById(userIdsWithView.keySet()).stream()
                .filter(u -> u.getDeletedAt() == null)
                .filter(u -> !onlyAlertViewers || Boolean.TRUE.equals(userIdsWithView.get(u.getId())))
                .map(u -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("userId",        u.getId());
                    m.put("username",      u.getUsername());
                    m.put("fullName",      u.getFullName());
                    m.put("email",         u.getEmail());
                    m.put("phone",         u.getPhone());
                    m.put("canViewAlerts", userIdsWithView.get(u.getId()));
                    return m;
                })
                .toList();
    }

    public record DefaultAssigneeReq(Long userId) {}

    /**
     * Set or clear the project's default assignee. On NEW alerts for this
     * project, admin copies this user into {@code AlertEvent.assignedTo}. The
     * assignee must have {@code can_view_alerts} on this project (via
     * project-grant or parent-client blanket grant) — otherwise 422.
     *
     * Pass {@code userId: null} to clear the default.
     */
    @PutMapping("/{id}/default-assignee")
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public Project setDefaultAssignee(@PathVariable Long id, @RequestBody DefaultAssigneeReq r) {
        Project pr = projects.findById(id)
                .orElseThrow(() -> new com.botree.admin.exception.ResourceNotFoundException("Project", id));
        if (r.userId() == null) {
            pr.setDefaultAssigneeUserId(null);
            return projects.save(pr);
        }
        var user = usersRepo.findById(r.userId()).orElse(null);
        if (user == null || user.getDeletedAt() != null) {
            throw new com.botree.admin.exception.ResourceNotFoundException("User", r.userId());
        }
        // Must have alert-view access via project or parent-client grant.
        boolean viaProject = projectAccess.findByProjectId(id).stream()
                .anyMatch(a -> a.getUserId().equals(r.userId()) && a.isCanViewAlerts());
        boolean viaClient  = clientAccess.findByClientId(pr.getClientId()).stream()
                .anyMatch(a -> a.getUserId().equals(r.userId()) && a.isCanViewAlerts());
        if (!viaProject && !viaClient) {
            throw new com.botree.admin.exception.BusinessRuleException(
                "User " + r.userId() + " has no can_view_alerts access on this project.");
        }
        pr.setDefaultAssigneeUserId(r.userId());
        return projects.save(pr);
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public Project restore(@PathVariable Long id) {
        Project p = projects.findById(id).orElseThrow();
        p.setDeletedAt(null);
        return projects.save(p);
    }
}
