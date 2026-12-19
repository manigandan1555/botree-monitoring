package com.botree.admin.controller;

import com.botree.admin.entity.FcmDevice;
import com.botree.admin.fcm.FcmService;
import com.botree.admin.repository.FcmDeviceRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class FcmController {

    private final FcmDeviceRepo devices;
    private final FcmService fcm;
    private final AccessScopeService scope;

    public record RegisterReq(String deviceToken, String platform) {}
    public record UnregisterReq(String deviceToken) {}

    @DeleteMapping("/api/v1/fcm/register")
    @PreAuthorize("@perm.has('FCM_SELF_REGISTER')")
    public void unregister(@RequestBody UnregisterReq r) {
        var s = scope.currentScope();
        devices.findByUserIdAndDeviceToken(s.getUserId(), r.deviceToken())
                .ifPresent(d -> { d.setActive(false); devices.save(d); });
    }

    @PostMapping("/api/v1/fcm/register")
    @PreAuthorize("@perm.has('FCM_SELF_REGISTER')")
    public FcmDevice register(@RequestBody RegisterReq r) {
        var s = scope.currentScope();
        // lastSeen auto-populated by @UpdateTimestamp
        return devices.save(FcmDevice.builder()
                .userId(s.getUserId()).deviceToken(r.deviceToken())
                .platform(r.platform() == null ? "ANDROID" : r.platform())
                .active(true).build());
    }

    public record DispatchReq(Long clientId, Long projectId, Long ruleId, String category,
                               String type, String title, String message,
                               Map<String, Object> payload) {}

    /** Agent-only. Protected by {@link com.botree.admin.security.AgentKeyFilter}. */
    @PostMapping("/api/internal/fcm/dispatch")
    public Map<String, Object> dispatch(@RequestBody DispatchReq r) {
        int sent = fcm.dispatch(r.clientId(), r.projectId(), r.ruleId(),
                r.title(), r.message(),
                Map.of("category", nn(r.category()), "type", nn(r.type())));
        return Map.of("sent", sent);
    }

    private String nn(String s) { return s == null ? "" : s; }
}
