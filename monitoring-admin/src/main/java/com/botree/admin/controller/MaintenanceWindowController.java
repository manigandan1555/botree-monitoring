package com.botree.admin.controller;

import com.botree.admin.entity.MaintenanceWindow;
import com.botree.admin.repository.MaintenanceWindowRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Scheduled downtime windows. During an active window, matching alerts still
 * ingest + appear in the feed, but admin skips FCM fan-out and escalation for
 * them — so a scheduled DB patch at 2am doesn't wake up on-call.
 *
 * Scope precedence (narrower wins visibility but ALL matching windows apply):
 *   clientId REQUIRED, + any combination of projectId / serverId / moduleType.
 *   A null field on the window = "any value on that dimension".
 */
@RestController
@RequestMapping("/api/v1/maintenance-windows")
@RequiredArgsConstructor
public class MaintenanceWindowController {

    private final MaintenanceWindowRepo repo;
    private final AccessScopeService scope;

    public record WindowReq(Long clientId, Long projectId, Long serverId, String moduleType,
                             LocalDateTime startsAt, LocalDateTime endsAt, String reason) {}

    /**
     * Lists windows. With no params: everything currently active + upcoming,
     * filtered to the caller's visible clients. With {@code clientId}: all
     * windows ever for that client (useful for admin audit).
     */
    @GetMapping
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public List<MaintenanceWindow> list(@RequestParam(required = false) Long clientId) {
        if (clientId != null) return repo.findByClientId(clientId);
        var s = scope.currentScope();
        List<Long> visible = s.getClientIds();
        if (visible.isEmpty()) return List.of();
        return repo.findAllCurrentOrUpcoming(LocalDateTime.now()).stream()
                .filter(w -> visible.contains(w.getClientId()))
                .toList();
    }

    @PostMapping
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public MaintenanceWindow create(@RequestBody WindowReq r) {
        if (r.clientId() == null) throw new IllegalArgumentException("clientId required");
        if (r.startsAt() == null || r.endsAt() == null)
            throw new IllegalArgumentException("startsAt and endsAt required");
        if (!r.endsAt().isAfter(r.startsAt()))
            throw new IllegalArgumentException("endsAt must be after startsAt");
        if (!scope.currentScope().getClientIds().contains(r.clientId()))
            throw new IllegalArgumentException("client out of scope");
        return repo.save(MaintenanceWindow.builder()
                .clientId(r.clientId()).projectId(r.projectId()).serverId(r.serverId())
                .moduleType(r.moduleType() == null ? null : r.moduleType().toUpperCase())
                .startsAt(r.startsAt()).endsAt(r.endsAt())
                .reason(r.reason())
                .createdBy(scope.currentScope().getUserId())
                .build());
    }

    /** End a window early (or cancel one that hasn't started). */
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public Map<String, Object> cancel(@PathVariable Long id) {
        MaintenanceWindow w = repo.findById(id).orElseThrow();
        if (!scope.currentScope().getClientIds().contains(w.getClientId()))
            throw new IllegalArgumentException("client out of scope");
        repo.deleteById(id);
        return Map.of("status", "cancelled");
    }
}
