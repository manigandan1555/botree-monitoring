package com.botree.admin.controller;

import com.botree.admin.entity.AppModule;
import com.botree.admin.entity.Project;
import com.botree.admin.repository.AppModuleRepo;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.service.AccessScopeService;
import com.botree.admin.service.AppModuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectRepo projects;
    private final AppModuleRepo modules;
    private final AppModuleService moduleService;
    private final AccessScopeService scope;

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

    @PostMapping("/{id}/restore")
    @PreAuthorize("@perm.has('PROJECT_MANAGE')")
    public Project restore(@PathVariable Long id) {
        Project p = projects.findById(id).orElseThrow();
        p.setDeletedAt(null);
        return projects.save(p);
    }
}
