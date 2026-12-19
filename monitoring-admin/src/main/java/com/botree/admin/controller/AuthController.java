package com.botree.admin.controller;

import com.botree.admin.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService auth;

    public record LoginReq(String username, String password) {}
    public record RefreshReq(String refreshToken) {}
    public record LogoutReq(String refreshToken, String fcmToken) {}

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginReq r) {
        return auth.login(r.username(), r.password());
    }

    @PostMapping("/refresh")
    public Map<String, Object> refresh(@RequestBody RefreshReq r) {
        return auth.refresh(r.refreshToken());
    }

    /**
     * Revokes the refresh token and, when {@code fcmToken} is provided,
     * deactivates the matching FCM device so the handset stops receiving
     * pushes after logout. Mobile clients should always include the device's
     * current FCM token on logout for shared-device safety.
     */
    @PostMapping("/logout")
    public Map<String, Object> logout(@RequestBody LogoutReq r) {
        auth.logout(r.refreshToken(), r.fcmToken());
        return Map.of("status", "ok");
    }
}
