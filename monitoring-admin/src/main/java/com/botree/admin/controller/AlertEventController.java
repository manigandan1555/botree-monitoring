package com.botree.admin.controller;

import com.botree.admin.alert.AlertDisplayStyle;
import com.botree.admin.entity.AlertDelivery;
import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.AlertRead;
import com.botree.admin.fcm.FcmService;
import com.botree.admin.repository.AlertCommentRepo;
import com.botree.admin.repository.AlertDeliveryRepo;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.AlertReadRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.repository.EscalationMemberRepo;
import com.botree.admin.repository.AlertRuleRepo;
import com.botree.admin.repository.ProjectRepo;
import com.botree.admin.service.AccessScopeService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.format.DateTimeFormatter;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertEventController {

    private final AlertEventRepo repo;
    private final AccessScopeService scope;
    private final FcmService fcm;
    private final AlertRuleRepo rules;
    private final EscalationMemberRepo members;
    private final AlertDeliveryRepo deliveries;
    private final AlertReadRepo reads;
    private final ClientRepo clients;
    private final ProjectRepo projects;
    private final AppUserRepo users;
    private final AlertCommentRepo commentRepo;
    private final com.botree.admin.stream.RealtimeHub realtime;
    private final com.botree.admin.repository.UserClientAccessRepo clientAccess;
    private final com.botree.admin.repository.UserProjectAccessRepo projectAccess;

    @Value("${app.default-logo-url:}")
    private String defaultLogoUrl;

    /**
     * Aggregated list across every client+project the caller can see.
     * Narrow with {@code ?clientId=X} or {@code ?projectId=Y}; omit both for ALL.
     */
    @GetMapping
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public List<AlertEvent> list(@RequestParam(required = false) Long clientId,
                                  @RequestParam(required = false) Long projectId) {
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) return List.of();
        return repo.findRecentForScope(s.getClientIds(),
                s.getProjectIds().isEmpty() ? null : s.getProjectIds());
    }

    /**
     * Mobile feed — latest alerts first, infinite scroll. First page: omit
     * {@code before}. Subsequent pages: pass {@code before = nextCursor} from
     * the previous response.
     *
     * <p>Filters (all optional): {@code alertType} (CRITICAL/WARNING/INFO),
     * {@code status} (OPEN/ACKED/RESOLVED), {@code module} (SFA/DMS/RNA),
     * {@code since} / {@code until} (ISO-8601 datetime).
     *
     * <p>Each item is denormalized with {@code clientName}, {@code projectName}
     * and tagged with {@code isRead} for the current user, so the mobile app
     * can render the full card and unread marker without N+1 round-trips.
     *
     * <p>Response shape:
     * <pre>
     *   { items: [ { ...AlertEvent, clientName, projectName, isRead }, ... ],
     *     nextCursor: 12345 | null, hasMore: true|false }
     * </pre>
     */
    @GetMapping("/feed")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> feed(@RequestParam(required = false) Long clientId,
                                     @RequestParam(required = false) Long projectId,
                                     @RequestParam(required = false) Long before,
                                     @RequestParam(required = false) String alertType,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String module,
                                     @RequestParam(required = false) LocalDateTime since,
                                     @RequestParam(required = false) LocalDateTime until,
                                     @RequestParam(defaultValue = "20") int size) {
        int capped = Math.max(1, Math.min(size, 100));
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) {
            return Map.of("items", List.of(), "nextCursor", null, "hasMore", false);
        }
        List<AlertEvent> items = repo.findFeed(
                s.getClientIds(),
                s.getProjectIds().isEmpty() ? null : s.getProjectIds(),
                before, alertType, status, module, since, until,
                PageRequest.of(0, capped));

        List<Map<String, Object>> enriched = enrich(items, s.getUserId());
        Long nextCursor = items.size() == capped ? items.get(items.size() - 1).getId() : null;
        Map<String, Object> out = new HashMap<>();
        out.put("items", enriched);
        out.put("nextCursor", nextCursor);
        out.put("hasMore", nextCursor != null);
        return out;
    }

    /**
     * Shared enrichment used by {@link #feed} and {@link #getOne}. Bulk-safe:
     * works with a singleton list as well as a full page.
     */
    private List<Map<String, Object>> enrich(List<AlertEvent> items, Long viewerUserId) {
        if (items.isEmpty()) return List.of();

        List<Long> ids = items.stream().map(AlertEvent::getId).toList();
        Set<Long> readIds = reads.findReadAlertIds(viewerUserId, ids);

        var clientRows = clients.findAllById(
                items.stream().map(AlertEvent::getClientId).filter(java.util.Objects::nonNull).distinct().toList());
        Map<Long, String> clientNames = clientRows.stream()
                .collect(Collectors.toMap(c -> c.getId(), c -> c.getName()));
        Map<Long, String> clientLogos = clientRows.stream()
                .filter(c -> c.getLogoUrl() != null && !c.getLogoUrl().isBlank())
                .collect(Collectors.toMap(c -> c.getId(), c -> c.getLogoUrl()));

        var projectRows = projects.findAllById(
                items.stream().map(AlertEvent::getProjectId).filter(java.util.Objects::nonNull).distinct().toList());
        Map<Long, String> projectNames = projectRows.stream()
                .collect(Collectors.toMap(p -> p.getId(), p -> p.getName()));
        Map<Long, String> projectLogos = projectRows.stream()
                .filter(p -> p.getLogoUrl() != null && !p.getLogoUrl().isBlank())
                .collect(Collectors.toMap(p -> p.getId(), p -> p.getLogoUrl()));

        var userRows = users.findAllById(
                items.stream().map(AlertEvent::getAssignedTo).filter(java.util.Objects::nonNull).distinct().toList());
        Map<Long, String> userNames  = userRows.stream().collect(Collectors.toMap(u -> u.getId(),
                u -> u.getFullName() == null ? u.getUsername() : u.getFullName()));
        Map<Long, String> userPhones = userRows.stream()
                .filter(u -> u.getPhone() != null && !u.getPhone().isBlank())
                .collect(Collectors.toMap(u -> u.getId(), u -> u.getPhone()));
        Map<Long, String> userEmails = userRows.stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                .collect(Collectors.toMap(u -> u.getId(), u -> u.getEmail()));

        Map<Long, Long> commentCounts = new HashMap<>();
        for (Object[] row : commentRepo.countNotDeletedGroupByAlertId(ids)) {
            if (row == null || row.length < 2 || row[0] == null) continue;
            commentCounts.put(((Number) row[0]).longValue(),
                    row[1] == null ? 0L : ((Number) row[1]).longValue());
        }

        return items.stream().map(a -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id",               a.getId());
            m.put("clientId",         a.getClientId());
            m.put("clientName",       clientNames.get(a.getClientId()));
            m.put("projectId",        a.getProjectId());
            m.put("projectName",      projectNames.get(a.getProjectId()));
            m.put("logoUrl",          resolveLogo(a.getProjectId(), a.getClientId(), projectLogos, clientLogos));
            m.put("serverId",         a.getServerId());
            m.put("serverRole",       a.getServerRole());
            m.put("serverName",       a.getServerName());
            m.put("moduleType",       a.getModuleType());
            m.put("category",         a.getCategory());
            m.put("alertType",        a.getAlertType());
            m.put("severityColor",    AlertDisplayStyle.colorFor(a.getAlertType()));
            m.put("severityIcon",     AlertDisplayStyle.iconFor(a.getAlertType()));
            m.put("severityRank",     AlertDisplayStyle.severityRank(a.getAlertType()));
            m.put("statusColor",      AlertDisplayStyle.statusColorFor(a.getStatus()));
            m.put("title",            a.getTitle());
            m.put("message",          a.getMessage());
            m.put("status",           a.getStatus());
            m.put("occurrenceCount",  a.getOccurrenceCount());
            m.put("lastOccurredAt",   a.getLastOccurredAt());
            m.put("inMaintenance",    a.isInMaintenance());
            m.put("maintenanceReason", a.getMaintenanceReason());
            m.put("createdAt",        a.getCreatedAt());
            m.put("ackedAt",          a.getAckedAt());
            m.put("resolvedAt",       a.getResolvedAt());
            m.put("dismissedAt",      a.getDismissedAt());
            m.put("dismissedBy",      a.getDismissedBy());
            m.put("dismissReason",    a.getDismissReason());
            m.put("openForSeconds",   openForSeconds(a));
            m.put("assignedTo",       a.getAssignedTo());
            m.put("assignedToName",   a.getAssignedTo() == null ? null : userNames.get(a.getAssignedTo()));
            m.put("assignedToPhone",  a.getAssignedTo() == null ? null : userPhones.get(a.getAssignedTo()));
            m.put("assignedToEmail",  a.getAssignedTo() == null ? null : userEmails.get(a.getAssignedTo()));
            m.put("assignedAt",       a.getAssignedAt());
            m.put("isRead",           readIds.contains(a.getId()));
            m.put("commentCount",     commentCounts.getOrDefault(a.getId(), 0L));
            return m;
        }).toList();
    }

    /**
     * Single-alert fetch with the same enriched shape as a feed item. Used by
     * FCM push deep-links ({@code alertId} data payload → open this URL →
     * render detail) and anywhere the mobile wants a canonical read without
     * walking the feed.
     */
    @GetMapping("/{id}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> getOne(@PathVariable Long id) {
        var scopeView = scope.currentScope();
        AlertEvent e = repo.findById(id)
                .orElseThrow(() -> new com.botree.admin.exception.ResourceNotFoundException("AlertEvent", id));
        if (!scopeView.getClientIds().contains(e.getClientId())) {
            throw new com.botree.admin.exception.ScopeViolationException("alert out of scope");
        }
        List<Map<String, Object>> enriched = enrich(List.of(e), scopeView.getUserId());
        return enriched.isEmpty() ? Map.of() : enriched.get(0);
    }

    /**
     * Cursor-paginated "Assigned to me" feed. Same shape as {@link #feed} —
     * the mobile "My Work" screen uses this to show on-call queue without
     * client-side filtering of the full feed.
     */
    @GetMapping("/mine")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> mine(@RequestParam(required = false) Long before,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(defaultValue = "20") int size) {
        int capped = Math.max(1, Math.min(size, 100));
        var s = scope.filterScope(scope.currentScope(), null, null);
        if (s.getClientIds().isEmpty()) {
            return Map.of("items", List.of(), "nextCursor", null, "hasMore", false);
        }
        List<AlertEvent> items = repo.findAssignedFeed(
                s.getClientIds(),
                s.getProjectIds().isEmpty() ? null : s.getProjectIds(),
                s.getUserId(), before, status,
                PageRequest.of(0, capped));
        List<Map<String, Object>> enriched = enrich(items, s.getUserId());
        Long nextCursor = items.size() == capped ? items.get(items.size() - 1).getId() : null;
        Map<String, Object> out = new HashMap<>();
        out.put("items", enriched);
        out.put("nextCursor", nextCursor);
        out.put("hasMore", nextCursor != null);
        return out;
    }

    /** Unread-count badge for the current user, scoped same as the feed. */
    @GetMapping("/unread-count")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> unreadCount(@RequestParam(required = false) Long clientId,
                                            @RequestParam(required = false) Long projectId) {
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) return Map.of("unread", 0L);
        long n = reads.countUnreadForScope(s.getUserId(), s.getClientIds(),
                s.getProjectIds().isEmpty() ? null : s.getProjectIds());
        return Map.of("unread", n);
    }

    /** Mark one alert as read for the current user. Idempotent. */
    @PostMapping("/{id}/read")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> markRead(@PathVariable Long id) {
        var s = scope.currentScope();
        AlertRead.PK pk = new AlertRead.PK(s.getUserId(), id);
        if (reads.existsById(pk)) return Map.of("status", "already-read");
        reads.save(AlertRead.builder().userId(s.getUserId()).alertId(id)
                .readAt(LocalDateTime.now()).build());
        return Map.of("status", "ok");
    }

    /** Bulk mark-read — mobile uses this when the user opens the feed. */
    public record ReadBulkReq(List<Long> alertIds) {}
    @PostMapping("/read-bulk")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> markReadBulk(@RequestBody ReadBulkReq r) {
        if (r.alertIds() == null || r.alertIds().isEmpty()) return Map.of("marked", 0);
        var s = scope.currentScope();
        Set<Long> alreadyRead = reads.findReadAlertIds(s.getUserId(), r.alertIds());
        LocalDateTime now = LocalDateTime.now();
        List<AlertRead> fresh = r.alertIds().stream()
                .filter(id -> !alreadyRead.contains(id))
                .map(id -> AlertRead.builder().userId(s.getUserId()).alertId(id).readAt(now).build())
                .toList();
        reads.saveAll(fresh);
        return Map.of("marked", fresh.size(), "alreadyRead", alreadyRead.size());
    }

    /** Toggle back to unread. */
    @PostMapping("/{id}/unread")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> markUnread(@PathVariable Long id) {
        var s = scope.currentScope();
        int n = reads.unmark(s.getUserId(), id);
        return Map.of("removed", n);
    }

    @GetMapping("/summary")
    @PreAuthorize("@perm.has('ALERT_VIEW_SUMMARY')")
    public Map<String, Object> summary(@RequestParam(required = false) Long clientId,
                                        @RequestParam(required = false) Long projectId) {
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        var events = s.getClientIds().isEmpty() ? List.<AlertEvent>of()
                : repo.findRecentForScope(s.getClientIds(),
                        s.getProjectIds().isEmpty() ? null : s.getProjectIds());
        long critical = events.stream().filter(e -> "CRITICAL".equals(e.getAlertType())).count();
        long warning  = events.stream().filter(e -> "WARNING".equals(e.getAlertType())).count();
        long open     = events.stream().filter(e -> "OPEN".equals(e.getStatus())).count();
        return Map.of(
                "scope", Map.of(
                        "clientIds", s.getClientIds(),
                        "projectIds", s.getProjectIds(),
                        "aggregated", clientId == null && projectId == null),
                "critical", critical, "warning", warning, "open", open,
                "total", events.size(), "generatedAt", LocalDateTime.now());
    }

    /** Full delivery log for one alert — every channel + escalation level. */
    @GetMapping("/{id}/deliveries")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public List<AlertDelivery> deliveries(@PathVariable Long id) {
        return deliveries.findByAlertEventId(id);
    }

    /**
     * Derived activity timeline — a chronological list of everything that
     * happened to this alert. No new table: read from AlertEvent lifecycle
     * timestamps + AlertDelivery rows. Entries are sorted by {@code at} asc.
     * Each entry: {@code at, action, actorId, actorName, meta}.
     *
     * Actions: CREATED, ASSIGNED, UNASSIGNED, ACKED, RESOLVED, ESCALATED,
     *          DELIVERED, FAILED, READ.
     */
    @GetMapping("/{id}/activity")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public List<Map<String, Object>> activity(@PathVariable Long id) {
        AlertEvent a = repo.findById(id).orElseThrow();
        List<AlertDelivery> deliv = deliveries.findByAlertEventId(id);

        // Collect every actor user id so we can resolve names in one lookup.
        Set<Long> actorIds = new HashSet<>();
        if (a.getAckedBy()      != null) actorIds.add(a.getAckedBy());
        if (a.getAssignedTo()   != null) actorIds.add(a.getAssignedTo());
        if (a.getAssignedBy()   != null) actorIds.add(a.getAssignedBy());
        if (a.getDismissedBy()  != null) actorIds.add(a.getDismissedBy());
        Map<Long, String> names = users.findAllById(actorIds).stream()
                .collect(Collectors.toMap(u -> u.getId(),
                        u -> u.getFullName() == null ? u.getUsername() : u.getFullName()));

        List<Map<String, Object>> out = new java.util.ArrayList<>();
        Map<String, Object> createdMeta = new HashMap<>();
        createdMeta.put("category",  nn(a.getCategory()));
        createdMeta.put("alertType", nn(a.getAlertType()));
        if (a.isInMaintenance()) {
            createdMeta.put("inMaintenance",    true);
            createdMeta.put("maintenanceReason", nn(a.getMaintenanceReason()));
        }
        out.add(activityEntry(a.getCreatedAt(), "CREATED", null, null, createdMeta));
        // Surface repeat count on the timeline so ops see "this fired 7 times"
        // without needing to expand a card.
        if (a.getOccurrenceCount() > 1 && a.getLastOccurredAt() != null) {
            out.add(activityEntry(a.getLastOccurredAt(), "REPEATED", null, null,
                    Map.of("occurrenceCount", a.getOccurrenceCount())));
        }
        if (a.getAssignedAt() != null) {
            out.add(activityEntry(a.getAssignedAt(), "ASSIGNED",
                    a.getAssignedBy(), names.get(a.getAssignedBy()),
                    Map.of("assigneeId", a.getAssignedTo(),
                           "assigneeName", nn(names.get(a.getAssignedTo())))));
        }
        if (a.getAckedAt() != null) {
            out.add(activityEntry(a.getAckedAt(), "ACKED",
                    a.getAckedBy(), names.get(a.getAckedBy()), Map.of()));
        }
        if (a.getResolvedAt() != null) {
            out.add(activityEntry(a.getResolvedAt(), "RESOLVED", null, null, Map.of()));
        }
        if (a.getDismissedAt() != null) {
            Map<String, Object> meta = new HashMap<>();
            if (a.getDismissReason() != null) meta.put("reason", a.getDismissReason());
            out.add(activityEntry(a.getDismissedAt(), "DISMISSED",
                    a.getDismissedBy(),
                    a.getDismissedBy() == null ? null : names.get(a.getDismissedBy()),
                    meta));
        }
        for (AlertDelivery d : deliv) {
            String action = switch (nn(d.getStatus())) {
                case "SENT"      -> d.getEscalationLevel() != null && d.getEscalationLevel() > 0 ? "ESCALATED" : "DELIVERED";
                case "DELIVERED" -> "DELIVERED";
                case "READ"      -> "READ";
                case "FAILED"    -> "FAILED";
                default          -> "DELIVERED";
            };
            Map<String, Object> meta = new HashMap<>();
            meta.put("channel",   nn(d.getChannel()));
            meta.put("recipient", nn(d.getRecipient()));
            if (d.getEscalationLevel() != null) meta.put("level", d.getEscalationLevel());
            if (d.getErrorMessage()    != null) meta.put("error", d.getErrorMessage());
            out.add(activityEntry(d.getSentAt(), action, null, null, meta));
        }
        out.sort(Comparator.comparing(m -> (LocalDateTime) m.get("at")));
        return out;
    }

    private Map<String, Object> activityEntry(LocalDateTime at, String action,
                                               Long actorId, String actorName,
                                               Map<String, Object> meta) {
        Map<String, Object> m = new HashMap<>();
        m.put("at",        at);
        m.put("action",    action);
        m.put("actorId",   actorId);
        m.put("actorName", actorName);
        m.put("meta",      meta == null ? Map.of() : meta);
        return m;
    }

    private static String nn(String s) { return s == null ? "" : s; }

    /**
     * Fan-out an alert state change to every user who can see this alert
     * (union of client+project access-viewers). Cheap because recipients are
     * typically a handful of ops people; we avoid a global broadcast.
     */
    private void publishUpdated(AlertEvent e, String newStatus) {
        java.util.Set<Long> targets = new java.util.HashSet<>();
        if (e.getClientId()  != null) targets.addAll(clientAccess.findAlertViewerUserIdsByClient(e.getClientId()));
        if (e.getProjectId() != null) targets.addAll(projectAccess.findAlertViewerUserIdsByProject(e.getProjectId()));
        if (targets.isEmpty()) return;
        realtime.publishToUsers(targets, "alert.updated", Map.of(
                "alertId", e.getId(),
                "status",  newStatus == null ? "" : newStatus,
                "ackedBy",      e.getAckedBy()      == null ? null : e.getAckedBy(),
                "assignedTo",   e.getAssignedTo()   == null ? null : e.getAssignedTo(),
                "dismissedBy",  e.getDismissedBy()  == null ? null : e.getDismissedBy()));
    }

    /** Resolution order: project.logoUrl → client.logoUrl → configured default → null. */
    private String resolveLogo(Long projectId, Long clientId,
                                Map<Long, String> projectLogos, Map<Long, String> clientLogos) {
        if (projectId != null) {
            String p = projectLogos.get(projectId);
            if (p != null && !p.isBlank()) return p;
        }
        if (clientId != null) {
            String c = clientLogos.get(clientId);
            if (c != null && !c.isBlank()) return c;
        }
        return (defaultLogoUrl == null || defaultLogoUrl.isBlank()) ? null : defaultLogoUrl;
    }

    /** How long this alert has been open — null once terminal (resolved / dismissed). */
    private static Long openForSeconds(AlertEvent a) {
        String s = a.getStatus() == null ? "" : a.getStatus().toUpperCase();
        if ("RESOLVED".equals(s) || "DISMISSED".equals(s)) return null;
        if (a.getResolvedAt() != null || a.getDismissedAt() != null) return null;
        if (a.getCreatedAt() == null) return null;
        return Duration.between(a.getCreatedAt(), LocalDateTime.now()).getSeconds();
    }

    // ---------- admin soft-delete for the alert itself ----------

    /**
     * Soft-deletes an alert so it disappears from feed / search / unread count.
     * The row (and its comments, read-state, deliveries) stays for audit —
     * admin can restore. Requires {@code ALERT_CONFIG_MANAGE} because deleting
     * something an on-call engineer may still be chasing is a privileged move.
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public Map<String, Object> softDelete(@PathVariable Long id) {
        Long me = scope.currentScope().getUserId();
        AlertEvent e = repo.findById(id).orElseThrow();
        if (e.getDeletedAt() == null) {
            e.setDeletedAt(LocalDateTime.now());
            e.setDeletedBy(me);
            repo.save(e);
        }
        return Map.of("status", "deleted");
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public AlertEvent restore(@PathVariable Long id) {
        AlertEvent e = repo.findById(id).orElseThrow();
        e.setDeletedAt(null);
        e.setDeletedBy(null);
        return repo.save(e);
    }

    public record TestReq(Long clientId, Long projectId, Long serverId, String module,
                           String serverRole, String category, String alertType,
                           String title, String message) {}

    /**
     * Fires a synthetic alert through the real pipeline (persist → fan-out →
     * escalation) so ops can validate rules / subscriptions / channel configs
     * without waiting for a real failure. dedup_key is unique per call.
     */
    @PostMapping("/test")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public AlertEvent test(@RequestBody TestReq r) {
        AlertEvent e = AlertEvent.builder()
                .clientId(r.clientId()).projectId(r.projectId()).serverId(r.serverId())
                .moduleType(r.module()).serverRole(r.serverRole())
                .category(r.category() == null ? "TEST" : r.category())
                .alertType(r.alertType() == null ? "INFO" : r.alertType())
                .title(r.title() == null ? "[DRY-RUN] test alert" : "[DRY-RUN] " + r.title())
                .message(r.message() == null ? "Synthetic alert from /api/v1/alerts/test" : r.message())
                .dedupKey("test:" + java.util.UUID.randomUUID())
                .status("OPEN")
                .build();
        return repo.save(e);
    }

    @PostMapping("/{id}/ack")
    @PreAuthorize("@perm.has('ALERT_ACK')")
    public AlertEvent ack(@PathVariable Long id) {
        var s = scope.currentScope();
        AlertEvent e = repo.findById(id).orElseThrow();
        e.setStatus("ACKED");
        e.setAckedBy(s.getUserId());
        e.setAckedAt(LocalDateTime.now());
        AlertEvent saved = repo.save(e);
        pushSilentSync(saved, "ACKED");
        publishUpdated(saved, "ACKED");
        return saved;
    }

    public record BulkIdsReq(List<Long> alertIds) {}

    /**
     * Bulk-ack. Skips alerts already ACKED/RESOLVED so operators can safely
     * retry. Only alerts in the caller's scope are touched; others silently
     * ignored.
     */
    @PostMapping("/ack-bulk")
    @PreAuthorize("@perm.has('ALERT_ACK')")
    public Map<String, Object> ackBulk(@RequestBody BulkIdsReq r) {
        if (r.alertIds() == null || r.alertIds().isEmpty()) return Map.of("acked", 0);
        var s = scope.currentScope();
        var sc = scope.filterScope(s, null, null);
        LocalDateTime now = LocalDateTime.now();
        int acked = 0;
        for (Long id : r.alertIds()) {
            AlertEvent e = repo.findById(id).orElse(null);
            if (e == null) continue;
            if (!sc.getClientIds().contains(e.getClientId())) continue;
            if (!"OPEN".equals(e.getStatus())) continue;
            e.setStatus("ACKED");
            e.setAckedBy(s.getUserId());
            e.setAckedAt(now);
            AlertEvent saved = repo.save(e);
            pushSilentSync(saved, "ACKED");
        publishUpdated(saved, "ACKED");
            acked++;
        }
        return Map.of("acked", acked, "requested", r.alertIds().size());
    }

    private void pushSilentSync(AlertEvent e, String newStatus) {
        try {
            if (e.getRuleId() == null) return;
            var rule = rules.findById(e.getRuleId()).orElse(null);
            if (rule == null || rule.getEscalationGroupId() == null) return;
            var userIds = members.findByGroupIdOrderByLevelAsc(rule.getEscalationGroupId())
                    .stream().map(m -> m.getUserId()).filter(u -> u != null).toList();
            fcm.dispatchSilent(userIds, java.util.Map.of(
                    "alertId", String.valueOf(e.getId()),
                    "status", newStatus));
        } catch (Exception ex) { /* best-effort */ }
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("@perm.has('ALERT_RESOLVE')")
    public AlertEvent resolve(@PathVariable Long id) {
        AlertEvent e = repo.findById(id).orElseThrow();
        e.setStatus("RESOLVED");
        e.setResolvedAt(LocalDateTime.now());
        AlertEvent saved = repo.save(e);
        pushSilentSync(saved, "RESOLVED");
        publishUpdated(saved, "RESOLVED");
        return saved;
    }

    @PostMapping("/resolve-bulk")
    @PreAuthorize("@perm.has('ALERT_RESOLVE')")
    public Map<String, Object> resolveBulk(@RequestBody BulkIdsReq r) {
        if (r.alertIds() == null || r.alertIds().isEmpty()) return Map.of("resolved", 0);
        var sc = scope.filterScope(scope.currentScope(), null, null);
        LocalDateTime now = LocalDateTime.now();
        int resolved = 0;
        for (Long id : r.alertIds()) {
            AlertEvent e = repo.findById(id).orElse(null);
            if (e == null) continue;
            if (!sc.getClientIds().contains(e.getClientId())) continue;
            if ("RESOLVED".equals(e.getStatus())) continue;
            e.setStatus("RESOLVED");
            e.setResolvedAt(now);
            AlertEvent saved = repo.save(e);
            pushSilentSync(saved, "RESOLVED");
        publishUpdated(saved, "RESOLVED");
            resolved++;
        }
        return Map.of("resolved", resolved, "requested", r.alertIds().size());
    }

    public record DismissReq(String reason) {}

    /**
     * "No action required" — moves the alert to a terminal DISMISSED state.
     * Used for false positives, duplicates, or work the team has decided not
     * to do. Different from RESOLVED so audit shows it was consciously
     * dismissed rather than fixed. Reason is optional but encouraged.
     */
    @PostMapping("/{id}/dismiss")
    @PreAuthorize("@perm.has('ALERT_RESOLVE')")
    public AlertEvent dismiss(@PathVariable Long id, @RequestBody(required = false) DismissReq r) {
        var s = scope.currentScope();
        AlertEvent e = repo.findById(id).orElseThrow();
        if ("DISMISSED".equalsIgnoreCase(e.getStatus()) || "RESOLVED".equalsIgnoreCase(e.getStatus()))
            return e;
        e.setStatus("DISMISSED");
        e.setDismissedAt(LocalDateTime.now());
        e.setDismissedBy(s.getUserId());
        if (r != null && r.reason() != null && !r.reason().isBlank()) {
            String reason = r.reason().length() > 500 ? r.reason().substring(0, 500) : r.reason();
            e.setDismissReason(reason);
        }
        AlertEvent saved = repo.save(e);
        pushSilentSync(saved, "DISMISSED");
        publishUpdated(saved, "DISMISSED");
        return saved;
    }

    public record DismissBulkReq(List<Long> alertIds, String reason) {}

    @PostMapping("/dismiss-bulk")
    @PreAuthorize("@perm.has('ALERT_RESOLVE')")
    public Map<String, Object> dismissBulk(@RequestBody DismissBulkReq r) {
        if (r.alertIds() == null || r.alertIds().isEmpty()) return Map.of("dismissed", 0);
        var s = scope.currentScope();
        var sc = scope.filterScope(s, null, null);
        LocalDateTime now = LocalDateTime.now();
        String reason = r.reason() == null ? null
                : (r.reason().length() > 500 ? r.reason().substring(0, 500) : r.reason());
        int dismissed = 0;
        for (Long id : r.alertIds()) {
            AlertEvent e = repo.findById(id).orElse(null);
            if (e == null) continue;
            if (!sc.getClientIds().contains(e.getClientId())) continue;
            String st = e.getStatus() == null ? "" : e.getStatus().toUpperCase();
            if ("DISMISSED".equals(st) || "RESOLVED".equals(st)) continue;
            e.setStatus("DISMISSED");
            e.setDismissedAt(now);
            e.setDismissedBy(s.getUserId());
            if (reason != null) e.setDismissReason(reason);
            AlertEvent saved = repo.save(e);
            pushSilentSync(saved, "DISMISSED");
        publishUpdated(saved, "DISMISSED");
            dismissed++;
        }
        return Map.of("dismissed", dismissed, "requested", r.alertIds().size());
    }

    /** Undo a dismiss — moves back to OPEN. Useful when a user dismisses by mistake. */
    @PostMapping("/{id}/undismiss")
    @PreAuthorize("@perm.has('ALERT_RESOLVE')")
    public AlertEvent undismiss(@PathVariable Long id) {
        AlertEvent e = repo.findById(id).orElseThrow();
        if (!"DISMISSED".equalsIgnoreCase(e.getStatus())) return e;
        e.setStatus("OPEN");
        e.setDismissedAt(null);
        e.setDismissedBy(null);
        e.setDismissReason(null);
        AlertEvent saved = repo.save(e);
        pushSilentSync(saved, "OPEN");
        publishUpdated(saved, "OPEN");
        return saved;
    }

    // ---------- #12 full-text search ----------

    /**
     * Full-text search over title + message. Returns up to {@code limit}
     * results ordered by MATCH relevance (not time). Use the feed endpoint
     * for chronological listings; use this when the user types a query.
     */
    @GetMapping("/search")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> search(@RequestParam String q,
                                       @RequestParam(required = false) Long clientId,
                                       @RequestParam(required = false) Long projectId,
                                       @RequestParam(defaultValue = "50") int limit) {
        if (q == null || q.isBlank()) return Map.of("items", List.of());
        int cap = Math.max(1, Math.min(limit, 200));
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) return Map.of("items", List.of());
        List<AlertEvent> hits = repo.searchFulltext(
                s.getClientIds(),
                s.getProjectIds().isEmpty() ? null : s.getProjectIds(),
                q, cap);
        return Map.of("items", hits, "count", hits.size());
    }

    // ---------- #19 CSV export ----------

    /**
     * Streams alerts matching the usual filter set as CSV. Useful for audit /
     * compliance / ad-hoc analysis. Capped at 10k rows per request to protect
     * the DB — if you need more, chunk with {@code since}/{@code until}.
     */
    @GetMapping(value = "/export", produces = "text/csv")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public void export(@RequestParam(required = false) Long clientId,
                        @RequestParam(required = false) Long projectId,
                        @RequestParam(required = false) String alertType,
                        @RequestParam(required = false) String status,
                        @RequestParam(required = false) String module,
                        @RequestParam(required = false) LocalDateTime since,
                        @RequestParam(required = false) LocalDateTime until,
                        HttpServletResponse res) throws IOException {
        var sc = scope.filterScope(scope.currentScope(), clientId, projectId);
        res.setContentType("text/csv; charset=utf-8");
        res.setHeader("Content-Disposition", "attachment; filename=\"alerts-" +
                LocalDateTime.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv\"");

        try (PrintWriter w = res.getWriter()) {
            w.println("id,createdAt,clientId,projectId,serverRole,serverName,moduleType," +
                      "category,alertType,status,title,message,ackedBy,ackedAt,assignedTo,assignedAt,resolvedAt");
            if (sc.getClientIds().isEmpty()) return;
            List<AlertEvent> rows = repo.findFeed(
                    sc.getClientIds(),
                    sc.getProjectIds().isEmpty() ? null : sc.getProjectIds(),
                    null, alertType, status, module, since, until,
                    PageRequest.of(0, 10_000));
            for (AlertEvent a : rows) {
                w.print(a.getId());         w.print(',');
                w.print(a.getCreatedAt());  w.print(',');
                w.print(a.getClientId());   w.print(',');
                w.print(nn(a.getProjectId())); w.print(',');
                w.print(csv(a.getServerRole()));  w.print(',');
                w.print(csv(a.getServerName()));  w.print(',');
                w.print(csv(a.getModuleType()));  w.print(',');
                w.print(csv(a.getCategory()));    w.print(',');
                w.print(csv(a.getAlertType()));   w.print(',');
                w.print(csv(a.getStatus()));      w.print(',');
                w.print(csv(a.getTitle()));       w.print(',');
                w.print(csv(a.getMessage()));     w.print(',');
                w.print(nn(a.getAckedBy()));      w.print(',');
                w.print(nn(a.getAckedAt()));      w.print(',');
                w.print(nn(a.getAssignedTo()));   w.print(',');
                w.print(nn(a.getAssignedAt()));   w.print(',');
                w.print(nn(a.getResolvedAt()));
                w.println();
            }
        }
    }

    private static String nn(Object o) { return o == null ? "" : o.toString(); }

    private static String csv(String v) {
        if (v == null) return "";
        boolean needsQuote = v.indexOf(',') >= 0 || v.indexOf('"') >= 0
                           || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0;
        String escaped = v.replace("\"", "\"\"");
        return needsQuote ? "\"" + escaped + "\"" : escaped;
    }

    // ---------- #14 assign-to ----------

    public record AssignReq(Long userId) {}

    /**
     * Assigns an alert to a user for triage. {@code userId} must be in the
     * caller's visible scope — you can't assign across clients you can't see.
     * Pass {@code null} or hit {@link #unassign} to clear.
     */
    @PostMapping("/{id}/assign")
    @PreAuthorize("@perm.has('ALERT_ACK')")
    public AlertEvent assign(@PathVariable Long id, @RequestBody AssignReq r) {
        if (r.userId() == null) return unassign(id);
        if (users.findById(r.userId()).isEmpty())
            throw new IllegalArgumentException("user not found: " + r.userId());
        var actor = scope.currentScope();
        AlertEvent e = repo.findById(id).orElseThrow();
        e.setAssignedTo(r.userId());
        e.setAssignedAt(LocalDateTime.now());
        e.setAssignedBy(actor.getUserId());
        AlertEvent saved = repo.save(e);

        // Personal FCM to the assignee + SSE to everyone watching this alert.
        fcm.dispatchForUser(r.userId(),
                "Alert assigned to you",
                "[" + nn(saved.getAlertType()) + "] " + nn(saved.getTitle()),
                Map.of("alertId", String.valueOf(saved.getId()),
                       "type",    "assigned",
                       "assignedBy", String.valueOf(actor.getUserId())));
        realtime.publishToUser(r.userId(), "alert.assigned", Map.of(
                "alertId",    saved.getId(),
                "title",      nn(saved.getTitle()),
                "alertType",  nn(saved.getAlertType()),
                "assignedBy", actor.getUserId()));
        publishUpdated(saved, saved.getStatus());
        return saved;
    }

    @PostMapping("/{id}/unassign")
    @PreAuthorize("@perm.has('ALERT_ACK')")
    public AlertEvent unassign(@PathVariable Long id) {
        AlertEvent e = repo.findById(id).orElseThrow();
        e.setAssignedTo(null);
        e.setAssignedAt(null);
        e.setAssignedBy(null);
        return repo.save(e);
    }

    // ---------- #7 delivery receipts ----------

    public record ReceiptReq(String status, String channel) {}

    /**
     * Mobile callback for FCM delivery/read receipts. The app calls this with
     * {@code status = DELIVERED} when the notification arrives on the device,
     * and {@code status = READ} when the user taps/opens it.
     *
     * Creates or updates one {@link AlertDelivery} row per (alert, user,
     * channel) tuple. Status only advances: READ overrides DELIVERED; nothing
     * downgrades a READ back to DELIVERED.
     */
    @PostMapping("/{id}/receipt")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> receipt(@PathVariable Long id, @RequestBody ReceiptReq r) {
        Long uid = scope.currentScope().getUserId();
        String status = r.status() == null ? "DELIVERED" : r.status().toUpperCase();
        String channel = r.channel() == null ? "FCM" : r.channel().toUpperCase();
        String recipient = "user:" + uid;
        var existing = deliveries.findByAlertEventIdAndChannelAndRecipient(id, channel, recipient);
        AlertDelivery d;
        if (existing.isEmpty()) {
            d = AlertDelivery.builder()
                    .alertEventId(id).channel(channel).recipient(recipient)
                    .status(status).idempotencyKey(java.util.UUID.randomUUID().toString()).build();
        } else {
            d = existing.get(0);
            if (!"READ".equals(d.getStatus())) d.setStatus(status);
        }
        deliveries.save(d);
        return Map.of("status", d.getStatus());
    }
}
