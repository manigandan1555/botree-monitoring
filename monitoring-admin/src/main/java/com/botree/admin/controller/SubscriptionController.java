package com.botree.admin.controller;

import com.botree.admin.audit.Audited;
import com.botree.admin.entity.NotificationSubscription;
import com.botree.admin.repository.NotificationSubscriptionRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * CRUD on per-user notification subscriptions.
 *
 * Only TECH_HEAD / PROJECT_HEAD / ADMIN (via SUBSCRIPTION_MANAGE) can create,
 * edit, or delete subscriptions for any user. Regular employees see and toggle
 * only their OWN subs via /mine.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final NotificationSubscriptionRepo repo;
    private final AccessScopeService scope;

    /**
     * ADMIN/TECH_HEAD may touch any subscription.
     * PROJECT_HEAD may only create/edit subs whose client_id or project_id
     * falls inside their current scope (set via bt_user_client_access +
     * bt_user_project_access). A sub with both NULL (global wildcard) is
     * reserved for ADMIN/TECH_HEAD because it reaches every alert.
     */
    private void assertAllowed(NotificationSubscription s) {
        var caller = scope.currentScope();
        if (caller.getRoles().contains("ADMIN") || caller.getRoles().contains("TECH_HEAD")) return;

        boolean globalWildcard = s.getClientId() == null && s.getProjectId() == null;
        if (globalWildcard)
            throw new org.springframework.security.access.AccessDeniedException(
                    "only ADMIN/TECH_HEAD may create global wildcard subscriptions");

        if (s.getClientId() != null
                && !caller.isSeeAllClients()
                && !caller.getClientIds().contains(s.getClientId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "client " + s.getClientId() + " outside your scope");
        }
        if (s.getProjectId() != null
                && !caller.isSeeAllClients()
                && !caller.getProjectIds().contains(s.getProjectId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "project " + s.getProjectId() + " outside your scope");
        }
    }

    // ---------- self-service (every employee) ----------

    @GetMapping("/mine")
    @PreAuthorize("@perm.has('SUBSCRIPTION_VIEW_OWN')")
    public List<NotificationSubscription> mine() {
        return repo.findByUserId(scope.currentScope().getUserId());
    }

    @PutMapping("/mine/{id}/toggle")
    @PreAuthorize("@perm.has('SUBSCRIPTION_TOGGLE_OWN')")
    public NotificationSubscription toggleMine(@PathVariable Long id) {
        var me = scope.currentScope().getUserId();
        NotificationSubscription s = repo.findById(id)
                .filter(x -> x.getUserId().equals(me))
                .orElseThrow(() -> new IllegalArgumentException("not yours"));
        s.setEnabled(!s.isEnabled());
        return repo.save(s);
    }

    // ---------- admin / head only ----------

    @GetMapping
    @PreAuthorize("@perm.has('SUBSCRIPTION_MANAGE')")
    public List<NotificationSubscription> list(@RequestParam(required = false) Long userId) {
        return userId == null ? repo.findAll() : repo.findByUserId(userId);
    }

    @PostMapping
    @PreAuthorize("@perm.has('SUBSCRIPTION_MANAGE')")
    @Audited(action = "SUBSCRIPTION_CREATE", targetType = "SUBSCRIPTION")
    public NotificationSubscription create(@RequestBody NotificationSubscription s) {
        assertAllowed(s);
        s.setId(null);
        s.setCreatedBy(scope.currentScope().getUserId());
        if (s.getChannels() == null || s.getChannels().isBlank()) s.setChannels("FCM,EMAIL");
        return repo.save(s);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('SUBSCRIPTION_MANAGE')")
    @Audited(action = "SUBSCRIPTION_UPDATE", targetType = "SUBSCRIPTION")
    public NotificationSubscription update(@PathVariable Long id, @RequestBody NotificationSubscription s) {
        var existing = repo.findById(id).orElseThrow();
        assertAllowed(existing);  // caller must be allowed to touch the row as it stands
        s.setId(id);
        s.setCreatedBy(existing.getCreatedBy());   // preserve audit
        if (s.getChannels() == null || s.getChannels().isBlank()) s.setChannels(existing.getChannels());
        assertAllowed(s);         // ...and allowed to make it what it becomes
        return repo.save(s);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('SUBSCRIPTION_MANAGE')")
    @Audited(action = "SUBSCRIPTION_DELETE", targetType = "SUBSCRIPTION")
    public void delete(@PathVariable Long id) {
        repo.findById(id).ifPresent(this::assertAllowed);
        repo.deleteById(id);
    }

    /** Bulk-assign a template subscription to many users at once. */
    public record BulkReq(List<Long> userIds, NotificationSubscription template) {}

    @PostMapping("/bulk")
    @PreAuthorize("@perm.has('SUBSCRIPTION_MANAGE')")
    @Audited(action = "SUBSCRIPTION_BULK", targetType = "SUBSCRIPTION")
    public List<NotificationSubscription> bulk(@RequestBody BulkReq req) {
        Long me = scope.currentScope().getUserId();
        return req.userIds().stream().map(uid -> {
            NotificationSubscription s = NotificationSubscription.builder()
                    .userId(uid)
                    .name(req.template().getName())
                    .enabled(req.template().isEnabled())
                    .clientId(req.template().getClientId())
                    .projectId(req.template().getProjectId())
                    .serverId(req.template().getServerId())
                    .serverRole(req.template().getServerRole())
                    .moduleType(req.template().getModuleType())
                    .category(req.template().getCategory())
                    .alertType(req.template().getAlertType())
                    .channels(req.template().getChannels() == null ? "FCM,EMAIL" : req.template().getChannels())
                    .quietHoursStart(req.template().getQuietHoursStart())
                    .quietHoursEnd(req.template().getQuietHoursEnd())
                    .timezone(req.template().getTimezone())
                    .createdBy(me)
                    .build();
            return repo.save(s);
        }).toList();
    }
}
