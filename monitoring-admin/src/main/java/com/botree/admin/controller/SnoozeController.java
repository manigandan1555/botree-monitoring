package com.botree.admin.controller;

import com.botree.admin.entity.AlertSnooze;
import com.botree.admin.repository.AlertSnoozeRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Per-user alert mutes. Scope options (one of):
 *   - null / null                 → mute EVERYTHING until expiresAt
 *   - MODULE / "DMS"              → mute all DMS alerts
 *   - CATEGORY / "JOB_FAILURE"    → mute that category
 *   - ALERT_TYPE / "INFO"         → mute informational alerts
 *   - CLIENT / "42"               → mute everything from that client
 *   - PROJECT / "7"               → mute everything from that project
 *
 * Expired rows are kept until retention cleanup — they count as inactive and
 * are shown separately so the user can see the history.
 */
@RestController
@RequestMapping("/api/v1/me/snoozes")
@RequiredArgsConstructor
public class SnoozeController {

    private final AlertSnoozeRepo snoozes;
    private final AccessScopeService scope;

    public record SnoozeReq(String scopeType, String scopeValue,
                             LocalDateTime expiresAt, String reason) {}

    @GetMapping
    public Map<String, Object> list() {
        Long uid = scope.currentScope().getUserId();
        var all = snoozes.findByUserId(uid);
        LocalDateTime now = LocalDateTime.now();
        var active = all.stream().filter(s -> s.getExpiresAt().isAfter(now)).toList();
        var past   = all.stream().filter(s -> !s.getExpiresAt().isAfter(now)).toList();
        return Map.of("active", active, "past", past);
    }

    @PostMapping
    public AlertSnooze create(@RequestBody SnoozeReq r) {
        if (r.expiresAt() == null || r.expiresAt().isBefore(LocalDateTime.now()))
            throw new IllegalArgumentException("expiresAt must be in the future");
        Long uid = scope.currentScope().getUserId();
        return snoozes.save(AlertSnooze.builder()
                .userId(uid)
                .scopeType(r.scopeType() == null ? null : r.scopeType().toUpperCase())
                .scopeValue(r.scopeValue())
                .expiresAt(r.expiresAt())
                .reason(r.reason())
                .build());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        Long uid = scope.currentScope().getUserId();
        var s = snoozes.findById(id).orElseThrow();
        if (!s.getUserId().equals(uid))
            throw new IllegalArgumentException("not your snooze");
        snoozes.deleteById(id);
        return Map.of("status", "ok");
    }
}
