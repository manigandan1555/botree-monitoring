package com.botree.admin.controller;

import com.botree.admin.audit.Audited;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.security.TokenVersionCache;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Low-frequency admin utilities.
 *
 *   POST /api/v1/admin/hash               -> bcrypt a plaintext (seed users without a Java REPL)
 *   POST /api/v1/admin/users/{id}/revoke  -> bump token_version to force every outstanding JWT to 401
 *
 * Tight RBAC: ADMIN role only. Everything is @Audited.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminUtilController {

    private final PasswordEncoder encoder;
    private final AppUserRepo users;
    private final TokenVersionCache versions;

    public record HashReq(String plaintext) {}

    @PostMapping("/hash")
    @Audited(action = "ADMIN_HASH_PASSWORD")
    public Map<String, String> hash(@RequestBody HashReq r) {
        if (r.plaintext() == null || r.plaintext().isBlank())
            throw new IllegalArgumentException("plaintext is required");
        return Map.of("hash", encoder.encode(r.plaintext()));
    }

    @PostMapping("/users/{id}/revoke")
    @Audited(action = "ADMIN_REVOKE_USER", targetType = "USER")
    public Map<String, Object> revoke(@PathVariable Long id) {
        var u = users.findById(id).orElseThrow();
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);
        versions.evict(id);
        return Map.of("userId", id, "newTokenVersion", u.getTokenVersion(),
                "note", "All outstanding JWTs for this user are now invalid.");
    }
}
