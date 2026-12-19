package com.botree.admin.controller;

import com.botree.admin.entity.Server;
import com.botree.admin.repository.ServerRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/servers")
@RequiredArgsConstructor
public class ServerController {

    private final ServerRepo repo;
    private final AccessScopeService scope;

    /** Aggregated across accessible projects by default; optional project + role filters. */
    @GetMapping
    @PreAuthorize("@perm.has('SERVER_VIEW')")
    public List<Server> list(@RequestParam(required = false) Long projectId,
                              @RequestParam(required = false) String role) {
        var s = scope.filterScope(scope.currentScope(), null, projectId);
        if (s.getProjectIds().isEmpty()) return List.of();

        List<Server> list = projectId != null
                ? (role != null ? repo.findByProjectIdAndServerRole(projectId, role)
                                : repo.findByProjectId(projectId))
                : repo.findByProjectIdIn(s.getProjectIds());

        if (role != null && projectId == null) {
            list = list.stream().filter(sv -> role.equals(sv.getServerRole())).toList();
        }
        return list;
    }

    /** Grouped by role for the UI's server overview card. */
    @GetMapping("/by-role")
    @PreAuthorize("@perm.has('SERVER_VIEW')")
    public Map<String, List<Server>> byRole(@RequestParam(required = false) Long projectId) {
        var s = scope.filterScope(scope.currentScope(), null, projectId);
        if (s.getProjectIds().isEmpty()) return Map.of();
        return repo.findByProjectIdIn(s.getProjectIds()).stream()
                .collect(Collectors.groupingBy(
                        sv -> sv.getServerRole() == null ? "OTHER" : sv.getServerRole()));
    }

    @PostMapping
    @PreAuthorize("@perm.has('SERVER_MANAGE')")
    public Server create(@RequestBody Server s) {
        if (s.getServerRole() == null || s.getServerRole().isBlank()) s.setServerRole("OTHER");
        return repo.save(s);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('SERVER_MANAGE')")
    public Server update(@PathVariable Long id, @RequestBody Server s) {
        s.setId(id);
        if (s.getServerRole() == null || s.getServerRole().isBlank()) s.setServerRole("OTHER");
        return repo.save(s);
    }
}
