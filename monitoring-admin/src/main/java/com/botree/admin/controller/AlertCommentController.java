package com.botree.admin.controller;

import com.botree.admin.entity.AlertComment;
import com.botree.admin.entity.AlertCommentReaction;
import com.botree.admin.entity.AlertEvent;
import com.botree.admin.entity.AppUser;
import com.botree.admin.fcm.FcmService;
import com.botree.admin.repository.AlertCommentReactionRepo;
import com.botree.admin.repository.AlertCommentRepo;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.service.AccessScopeService;
import com.botree.admin.stream.RealtimeHub;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Conversation per alert. Flat ordering by id desc so the mobile app loads the
 * newest message first and scrolls up to see older — cursor pagination via
 * {@code before} / {@code size} matching the alerts feed convention.
 *
 * <p>Replies are modelled by {@code parentId} but not threaded in the response;
 * the UI can group by parent locally. Bodies are plain text — emoji are just
 * UTF-8 characters (the column is utf8mb4).
 *
 * <p>Reactions are per {@code (comment, user, emoji)}. Adding the same emoji
 * twice is a no-op; different emojis from the same user are separate rows.
 */
@RestController
@RequestMapping("/api/v1/alerts/{alertId}/comments")
@RequiredArgsConstructor
public class AlertCommentController {

    private static final int MAX_BODY_LENGTH = 4000;
    /** Matches @username — letters, digits, underscore, dot, hyphen. Not greedy on punctuation. */
    private static final Pattern MENTION = Pattern.compile("@([A-Za-z0-9_.\\-]{2,64})");

    private final AlertCommentRepo comments;
    private final AlertCommentReactionRepo reactions;
    private final AppUserRepo users;
    private final AlertEventRepo alerts;
    private final AccessScopeService scope;
    private final FcmService fcm;
    private final RealtimeHub realtime;

    public record NewCommentReq(String body, Long parentId) {}
    public record EditCommentReq(String body) {}
    public record ReactReq(String emoji) {}

    /**
     * Paginated conversation. Returns one page, newest first, plus a
     * {@code nextCursor} to fetch the next older page.
     */
    @GetMapping
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> list(@PathVariable Long alertId,
                                     @RequestParam(required = false) Long before,
                                     @RequestParam(defaultValue = "30") int size) {
        int capped = Math.max(1, Math.min(size, 200));
        List<AlertComment> page = comments.findForAlert(alertId, before, PageRequest.of(0, capped));
        if (page.isEmpty()) return Map.of("items", List.of(), "nextCursor", null, "hasMore", false);

        Map<Long, String> userNames = users.findAllById(
                page.stream().map(AlertComment::getUserId).distinct().toList()
        ).stream().collect(Collectors.toMap(u -> u.getId(),
                u -> u.getFullName() == null ? u.getUsername() : u.getFullName()));

        Long me = scope.currentScope().getUserId();

        // One reaction lookup for the whole page; aggregate per comment+emoji.
        List<AlertCommentReaction> rs = reactions.findByCommentIdIn(
                page.stream().map(AlertComment::getId).toList());
        Map<Long, Map<String, long[]>> perComment = new HashMap<>();   // alertId → emoji → [count, mine(0/1)]
        for (AlertCommentReaction r : rs) {
            var m = perComment.computeIfAbsent(r.getCommentId(), k -> new LinkedHashMap<>());
            long[] slot = m.computeIfAbsent(r.getEmoji(), k -> new long[]{0, 0});
            slot[0] += 1;
            if (Objects.equals(r.getUserId(), me)) slot[1] = 1;
        }

        List<Map<String, Object>> items = page.stream().map(c -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id",        c.getId());
            m.put("alertId",   c.getAlertId());
            m.put("userId",    c.getUserId());
            m.put("userName",  userNames.get(c.getUserId()));
            m.put("parentId",  c.getParentId());
            m.put("body",      c.getDeletedAt() == null ? c.getBody() : null);
            m.put("deleted",   c.getDeletedAt() != null);
            m.put("createdAt", c.getCreatedAt());
            m.put("updatedAt", c.getUpdatedAt());
            Map<String, long[]> byEmoji = perComment.getOrDefault(c.getId(), Map.of());
            m.put("reactions", byEmoji.entrySet().stream().map(e -> Map.of(
                    "emoji", e.getKey(),
                    "count", e.getValue()[0],
                    "mine",  e.getValue()[1] == 1)).toList());
            m.put("canEdit",   Objects.equals(c.getUserId(), me) && c.getDeletedAt() == null);
            return m;
        }).toList();

        Long nextCursor = page.size() == capped ? page.get(page.size() - 1).getId() : null;
        Map<String, Object> out = new HashMap<>();
        out.put("items", items);
        out.put("nextCursor", nextCursor);
        out.put("hasMore", nextCursor != null);
        return out;
    }

    @PostMapping
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public AlertComment post(@PathVariable Long alertId, @RequestBody NewCommentReq r) {
        validateBody(r.body());
        Long me = scope.currentScope().getUserId();
        String body = r.body().trim();
        AlertComment saved = comments.save(AlertComment.builder()
                .alertId(alertId).userId(me)
                .parentId(r.parentId())
                .body(body).build());

        // SSE to every ops user with access to this alert so open threads
        // update live. Keep payload minimal; client refetches comment + user.
        AlertEvent parent = alerts.findById(alertId).orElse(null);
        Set<Long> viewers = resolveAlertViewers(parent);
        viewers.remove(me); // the author already sees their own message
        if (!viewers.isEmpty()) {
            realtime.publishToUsers(viewers, "alert.comment", Map.of(
                    "alertId",   alertId,
                    "commentId", saved.getId(),
                    "userId",    me));
        }

        // @mentions → FCM + SSE for each matched user, deduped
        Set<Long> mentioned = resolveMentionedUserIds(body);
        mentioned.remove(me);
        if (!mentioned.isEmpty()) {
            String commenterName = users.findById(me)
                    .map(u -> u.getFullName() == null ? u.getUsername() : u.getFullName())
                    .orElse("Someone");
            String preview = body.length() > 140 ? body.substring(0, 140) + "…" : body;
            for (Long uid : mentioned) {
                fcm.dispatchForUser(uid,
                        commenterName + " mentioned you",
                        preview,
                        Map.of("alertId",   String.valueOf(alertId),
                               "commentId", String.valueOf(saved.getId()),
                               "type",      "mention"));
                realtime.publishToUser(uid, "alert.mention", Map.of(
                        "alertId",   alertId,
                        "commentId", saved.getId(),
                        "by",        me,
                        "byName",    commenterName));
            }
        }

        return saved;
    }

    /** All users with can_view_alerts access to the alert's client or project. */
    private Set<Long> resolveAlertViewers(AlertEvent a) {
        // Mutable so callers can strip the author via .remove() without crashing.
        if (a == null) return new HashSet<>();
        Set<Long> out = new HashSet<>();
        if (a.getClientId()  != null) out.addAll(clientAccess().findAlertViewerUserIdsByClient(a.getClientId()));
        if (a.getProjectId() != null) out.addAll(projectAccess().findAlertViewerUserIdsByProject(a.getProjectId()));
        return out;
    }

    /** Parse @username tokens, resolve to user ids (dropping unknown handles). */
    private Set<Long> resolveMentionedUserIds(String body) {
        Matcher m = MENTION.matcher(body);
        Set<String> handles = new HashSet<>();
        while (m.find()) handles.add(m.group(1));
        // Return a mutable set — callers (post()) mutate it to strip self-mentions.
        if (handles.isEmpty()) return new HashSet<>();
        Set<Long> ids = new HashSet<>();
        for (String h : handles) {
            users.findByUsername(h).ifPresent(u -> {
                if (u.getDeletedAt() == null) ids.add(u.getId());
            });
        }
        return ids;
    }

    // Injected via method accessors to avoid field order coupling with the main injection block.
    private com.botree.admin.repository.UserClientAccessRepo clientAccessRepo;
    private com.botree.admin.repository.UserProjectAccessRepo projectAccessRepo;
    private com.botree.admin.repository.UserClientAccessRepo  clientAccess()  { return clientAccessRepo;  }
    private com.botree.admin.repository.UserProjectAccessRepo projectAccess() { return projectAccessRepo; }

    @org.springframework.beans.factory.annotation.Autowired
    void wireAccessRepos(com.botree.admin.repository.UserClientAccessRepo ca,
                          com.botree.admin.repository.UserProjectAccessRepo pa) {
        this.clientAccessRepo = ca;
        this.projectAccessRepo = pa;
    }

    /** Edit own comment. Admin override not supported — use delete instead. */
    @PatchMapping("/{commentId}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public AlertComment edit(@PathVariable Long alertId, @PathVariable Long commentId,
                              @RequestBody EditCommentReq r) {
        validateBody(r.body());
        Long me = scope.currentScope().getUserId();
        AlertComment c = comments.findById(commentId).orElseThrow();
        if (!Objects.equals(c.getAlertId(), alertId))
            throw new IllegalArgumentException("comment does not belong to this alert");
        if (!Objects.equals(c.getUserId(), me))
            throw new IllegalArgumentException("not your comment");
        if (c.getDeletedAt() != null)
            throw new IllegalArgumentException("comment is deleted");
        c.setBody(r.body().trim());
        c.setUpdatedAt(LocalDateTime.now());
        return comments.save(c);
    }

    /**
     * Soft-delete. Own comment: any user. Other users' comments: requires
     * {@code ALERT_CONFIG_MANAGE} (admin/moderator). The row stays so replies
     * keep context — the UI renders a "[deleted]" tombstone.
     */
    @DeleteMapping("/{commentId}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> delete(@PathVariable Long alertId, @PathVariable Long commentId) {
        var s = scope.currentScope();
        AlertComment c = comments.findById(commentId).orElseThrow();
        if (!Objects.equals(c.getAlertId(), alertId))
            throw new IllegalArgumentException("comment does not belong to this alert");
        boolean isMine = Objects.equals(c.getUserId(), s.getUserId());
        boolean isMod  = s.getRoles() != null &&
                (s.getRoles().contains("ADMIN") || s.getRoles().contains("TECH_HEAD"));
        if (!isMine && !isMod)
            throw new IllegalArgumentException("not allowed to delete this comment");
        if (c.getDeletedAt() == null) {
            c.setDeletedAt(LocalDateTime.now());
            comments.save(c);
        }
        return Map.of("status", "deleted");
    }

    // ---------- reactions ----------

    @PostMapping("/{commentId}/reactions")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> react(@PathVariable Long alertId,
                                      @PathVariable Long commentId,
                                      @RequestBody ReactReq r) {
        if (r.emoji() == null || r.emoji().isBlank() || r.emoji().length() > 32)
            throw new IllegalArgumentException("emoji must be 1..32 chars");
        Long me = scope.currentScope().getUserId();
        AlertComment c = comments.findById(commentId).orElseThrow();
        if (!Objects.equals(c.getAlertId(), alertId))
            throw new IllegalArgumentException("comment does not belong to this alert");
        var pk = new AlertCommentReaction.PK(commentId, me, r.emoji());
        if (reactions.existsById(pk)) return Map.of("status", "already-reacted");
        reactions.save(AlertCommentReaction.builder()
                .commentId(commentId).userId(me).emoji(r.emoji()).build());
        return Map.of("status", "ok");
    }

    @DeleteMapping("/{commentId}/reactions/{emoji}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> unreact(@PathVariable Long alertId,
                                        @PathVariable Long commentId,
                                        @PathVariable String emoji) {
        Long me = scope.currentScope().getUserId();
        var pk = new AlertCommentReaction.PK(commentId, me, emoji);
        if (!reactions.existsById(pk)) return Map.of("status", "no-reaction");
        reactions.deleteById(pk);
        return Map.of("status", "removed");
    }

    private static void validateBody(String body) {
        if (body == null || body.trim().isEmpty())
            throw new IllegalArgumentException("body required");
        if (body.length() > MAX_BODY_LENGTH)
            throw new IllegalArgumentException("body > " + MAX_BODY_LENGTH + " chars");
    }
}
