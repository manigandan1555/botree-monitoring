package com.botree.admin.service;

import com.botree.admin.entity.AppUser;
import com.botree.admin.entity.Permission;
import com.botree.admin.entity.RefreshToken;
import com.botree.admin.entity.Role;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.FcmDeviceRepo;
import com.botree.admin.security.JwtService;
import com.botree.admin.security.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AppUserRepo users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RefreshTokenService refreshSvc;
    private final FcmDeviceRepo fcmDevices;

    public Map<String, Object> login(String username, String password) {
        AppUser u = users.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("invalid credentials"));
        if (!encoder.matches(password, u.getPasswordHash()))
            throw new IllegalArgumentException("invalid credentials");
        return issueFor(u);
    }

    public Map<String, Object> refresh(String refreshToken) {
        // Reuse detection: if the token exists but is already revoked, treat it
        // as a leak. Revoke every refresh token for that user and bump their
        // tokenVersion so all outstanding JWTs become invalid immediately. The
        // caller still gets an error — they must re-login with password.
        var raw = refreshSvc.findRaw(refreshToken);
        if (raw.isPresent() && raw.get().isRevoked()) {
            Long userId = raw.get().getUserId();
            users.findById(userId).ifPresent(u -> {
                u.setTokenVersion(u.getTokenVersion() + 1);
                users.save(u);
            });
            refreshSvc.revokeAllForUser(userId);
            log.warn("refresh token REUSE detected for user {} — all sessions invalidated", userId);
            throw new IllegalArgumentException("refresh token reuse detected — please log in again");
        }

        RefreshToken rt = refreshSvc.validate(refreshToken)
                .orElseThrow(() -> new IllegalArgumentException("invalid refresh token"));
        AppUser u = users.findById(rt.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("user missing"));
        refreshSvc.revoke(refreshToken);
        return issueFor(u);
    }

    public void logout(String refreshToken) { logout(refreshToken, null); }

    /**
     * Revokes the refresh token and, if the caller provided an {@code fcmToken},
     * deactivates the matching {@code bt_fcm_device} row so the device stops
     * receiving pushes. Important for shared-device scenarios: without this, a
     * logout leaves the next user receiving the previous user's alerts.
     */
    public void logout(String refreshToken, String fcmToken) {
        RefreshToken rt = refreshSvc.validate(refreshToken).orElse(null);
        refreshSvc.revoke(refreshToken);
        if (fcmToken == null || fcmToken.isBlank() || rt == null) return;
        try {
            fcmDevices.findByUserIdAndDeviceToken(rt.getUserId(), fcmToken)
                    .ifPresent(d -> { d.setActive(false); fcmDevices.save(d); });
        } catch (Exception e) {
            log.warn("fcm device deactivate on logout failed: {}", e.getMessage());
        }
    }

    private Map<String, Object> issueFor(AppUser u) {
        Set<String> roleCodes = u.getRoles().stream().map(Role::getCode).collect(Collectors.toSet());
        Set<String> perms = u.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getCode)
                .collect(Collectors.toSet());

        String access = jwt.issueAccess(u.getId(), u.getUsername(), u.getTokenVersion(), roleCodes, perms);
        String refresh = refreshSvc.issue(u.getId()).getToken();
        return Map.of(
                "accessToken", access,
                "refreshToken", refresh,
                "tokenType", "Bearer",
                "user", Map.of("id", u.getId(), "username", u.getUsername(),
                               "email", u.getEmail(), "fullName", u.getFullName(),
                               "roles", roleCodes, "permissions", perms));
    }
}
