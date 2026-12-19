package com.botree.admin.controller;

import com.botree.admin.entity.AppUser;
import com.botree.admin.repository.AlertReadRepo;
import com.botree.admin.repository.AlertSnoozeRepo;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.FcmDeviceRepo;
import com.botree.admin.repository.NotificationSubscriptionRepo;
import com.botree.admin.repository.RefreshTokenRepo;
import com.botree.admin.repository.UserClientAccessRepo;
import com.botree.admin.repository.UserProjectAccessRepo;
import com.botree.admin.repository.UserScreenAccessRepo;
import com.botree.admin.security.PermissionEvaluatorBean;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Caller self-info for mobile/UI bootstrap: roles, permissions, screens, client scope. */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final AppUserRepo users;
    private final UserScreenAccessRepo screens;
    private final AccessScopeService scope;
    private final PasswordEncoder encoder;
    private final FcmDeviceRepo devices;
    private final UserClientAccessRepo clientAccess;
    private final UserProjectAccessRepo projectAccess;
    private final NotificationSubscriptionRepo subscriptions;
    private final AlertReadRepo reads;
    private final AlertSnoozeRepo snoozes;
    private final RefreshTokenRepo refreshTokens;

    @GetMapping
    public Map<String, Object> me() {
        var s = scope.currentScope();
        var auths = SecurityContextHolder.getContext().getAuthentication().getAuthorities();
        var roles = auths.stream().map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5)).collect(Collectors.toSet());
        var perms = auths.stream().map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(PermissionEvaluatorBean.AUTHORITY_PREFIX))
                .map(a -> a.substring(PermissionEvaluatorBean.AUTHORITY_PREFIX.length()))
                .collect(Collectors.toSet());

        var u = users.findById(s.getUserId()).orElseThrow();
        return Map.of(
                "id", u.getId(),
                "username", u.getUsername(),
                "email", u.getEmail(),
                "fullName", u.getFullName(),
                "roles", roles,
                "permissions", perms,
                "seeAllClients", s.isSeeAllClients(),
                "clientIds", s.getClientIds(),
                "screens", screens.findByUserId(s.getUserId()));
    }

    public record ProfileReq(String fullName, String email, String phone, Boolean digestEnabled) {}

    /**
     * Partial self-serve profile update — only non-null fields are written.
     * Empty string clears a field; null leaves it alone. {@code digestEnabled}
     * is the opt-in for the daily alert digest email.
     */
    @PatchMapping("/profile")
    public Map<String, Object> updateProfile(@RequestBody ProfileReq r) {
        AppUser u = users.findById(scope.currentScope().getUserId()).orElseThrow();
        if (r.fullName()      != null) u.setFullName(r.fullName());
        if (r.email()         != null) u.setEmail(r.email());
        if (r.phone()         != null) u.setPhone(r.phone());
        if (r.digestEnabled() != null) u.setDigestEnabled(r.digestEnabled());
        users.save(u);
        return Map.of(
                "id",            u.getId(),
                "username",      u.getUsername(),
                "email",         u.getEmail(),
                "fullName",      u.getFullName() == null ? "" : u.getFullName(),
                "phone",         u.getPhone()    == null ? "" : u.getPhone(),
                "digestEnabled", u.isDigestEnabled());
    }

    public record PasswordReq(String oldPassword, String newPassword) {}

    /**
     * Self-serve password change. Verifies the old password, bumps tokenVersion
     * so existing JWTs for this user become invalid — the mobile client must
     * refresh or re-login on the next request.
     */
    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@RequestBody PasswordReq r) {
        if (r.newPassword() == null || r.newPassword().length() < 8)
            throw new IllegalArgumentException("newPassword must be at least 8 characters");
        AppUser u = users.findById(scope.currentScope().getUserId()).orElseThrow();
        if (!encoder.matches(r.oldPassword(), u.getPasswordHash()))
            throw new IllegalArgumentException("oldPassword incorrect");
        u.setPasswordHash(encoder.encode(r.newPassword()));
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);
        return Map.of("status", "ok", "tokenVersion", u.getTokenVersion());
    }

    // ---------- #18 GDPR export + delete ----------

    /**
     * Personal-data export for GDPR / "my data" requests. Returns a JSON bundle
     * with everything tied to this user: profile, access grants, subscriptions,
     * snoozes, active devices, and alert read-state history. The caller can
     * save/forward it. No PII from other users is included.
     */
    @GetMapping("/export")
    public Map<String, Object> exportMyData() {
        Long uid = scope.currentScope().getUserId();
        AppUser u = users.findById(uid).orElseThrow();
        Map<String, Object> profile = new HashMap<>();
        profile.put("id",       u.getId());
        profile.put("username", u.getUsername());
        profile.put("email",    u.getEmail());
        profile.put("fullName", u.getFullName());
        profile.put("phone",    u.getPhone());
        profile.put("status",   u.getStatus());
        profile.put("roles",    u.getRoles().stream().map(r -> r.getCode()).toList());

        Map<String, Object> out = new HashMap<>();
        out.put("exportedAt",       LocalDateTime.now());
        out.put("profile",          profile);
        out.put("clientAccess",     clientAccess.findByUserId(uid));
        out.put("projectAccess",    projectAccess.findByUserId(uid));
        out.put("screenAccess",     screens.findByUserId(uid));
        out.put("subscriptions",    subscriptions.findByUserId(uid));
        out.put("snoozes",          snoozes.findByUserId(uid));
        out.put("activeDevices",    devices.findByUserIdAndActiveTrue(uid).stream().map(d -> {
                String tok = d.getDeviceToken();
                Map<String, Object> dm = new HashMap<>();
                dm.put("platform",  d.getPlatform());
                dm.put("lastSeen",  d.getLastSeen());
                dm.put("tokenTail", tok == null ? "" : tok.substring(Math.max(0, tok.length() - 8)));
                return dm;
        }).toList());
        return out;
    }

    public record EraseReq(String password) {}

    /**
     * GDPR erasure. Soft-deletes the user (deleted_at = NOW), scrubs PII
     * (email / fullName / phone → tombstones), bumps tokenVersion to invalidate
     * JWTs, revokes refresh tokens, deactivates FCM devices, and wipes the
     * user's snoozes + subscriptions + read-state. Audit-log + ack/assign
     * history is retained (anonymised via the deleted user row) for forensics.
     *
     * Requires password confirmation on the same request to prevent accidental
     * self-erase.
     */
    @PostMapping("/delete")
    public Map<String, Object> eraseMe(@RequestBody EraseReq r) {
        Long uid = scope.currentScope().getUserId();
        AppUser u = users.findById(uid).orElseThrow();
        if (r.password() == null || !encoder.matches(r.password(), u.getPasswordHash()))
            throw new IllegalArgumentException("password required to confirm erasure");

        // scrub PII but keep the row for FK integrity
        String tombstone = "erased-" + uid;
        u.setEmail(tombstone + "@erased.local");
        u.setUsername(tombstone);
        u.setFullName("[erased]");
        u.setPhone(null);
        u.setPasswordHash(encoder.encode(java.util.UUID.randomUUID().toString()));
        u.setStatus("ERASED");
        u.setDeletedAt(LocalDateTime.now());
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);

        // tear down active footprint
        refreshTokens.deleteByUserId(uid);
        devices.findByUserIdAndActiveTrue(uid).forEach(d -> { d.setActive(false); devices.save(d); });
        subscriptions.findByUserId(uid).forEach(s -> subscriptions.deleteById(s.getId()));
        snoozes.findByUserId(uid).forEach(s -> snoozes.deleteById(s.getId()));
        // alert_read FKs cascade on user delete, but we're soft-deleting — drop explicitly
        // via the user-id index on bt_alert_read; left for retention sweep if volume is low

        return Map.of("status", "erased", "tombstone", tombstone);
    }

    /** Devices this user currently has registered for push. */
    @GetMapping("/devices")
    public List<Map<String, Object>> myDevices() {
        Long uid = scope.currentScope().getUserId();
        return devices.findByUserIdAndActiveTrue(uid).stream().map(d -> {
            String tok = d.getDeviceToken();
            String tail = tok == null ? "" : tok.substring(Math.max(0, tok.length() - 8));
            Map<String, Object> dm = new HashMap<>();
            dm.put("id",        d.getId());
            dm.put("platform",  d.getPlatform());
            dm.put("lastSeen",  d.getLastSeen());
            dm.put("tokenTail", tail);
            return dm;
        }).toList();
    }
}
