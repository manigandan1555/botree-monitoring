package com.botree.admin.security;

import com.botree.admin.entity.RefreshToken;
import com.botree.admin.repository.RefreshTokenRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepo repo;

    @Value("${security.jwt.refresh-ttl-seconds:1209600}") // 14 days
    private long refreshTtl;

    private final SecureRandom rng = new SecureRandom();

    @Transactional
    public RefreshToken issue(Long userId) {
        byte[] raw = new byte[64]; rng.nextBytes(raw);
        // issuedAt auto-populated by @CreationTimestamp
        return repo.save(RefreshToken.builder()
                .userId(userId)
                .token(Base64.getUrlEncoder().withoutPadding().encodeToString(raw))
                .expiresAt(LocalDateTime.now().plusSeconds(refreshTtl))
                .revoked(false).build());
    }

    public Optional<RefreshToken> validate(String token) {
        return repo.findByToken(token)
                .filter(t -> !t.isRevoked())
                .filter(t -> t.getExpiresAt().isAfter(LocalDateTime.now()));
    }

    /**
     * Looks up a token without filtering on {@code revoked}. Used by the auth
     * flow to detect reuse of a previously-revoked token (leak signal).
     */
    public Optional<RefreshToken> findRaw(String token) {
        return repo.findByToken(token);
    }

    @Transactional
    public void revoke(String token) {
        repo.findByToken(token).ifPresent(t -> { t.setRevoked(true); repo.save(t); });
    }

    /** Revokes every outstanding refresh token for a user. Used on reuse detection. */
    @Transactional
    public void revokeAllForUser(Long userId) { repo.deleteByUserId(userId); }
}
