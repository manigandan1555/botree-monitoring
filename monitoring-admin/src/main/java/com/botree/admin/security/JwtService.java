package com.botree.admin.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Date;

@Service
public class JwtService {

    @Value("${security.jwt.secret:change-me-change-me-change-me-change-me}")
    private String secret;

    @Value("${security.jwt.access-ttl-seconds:900}")
    private long accessTtl;

    private SecretKey key() { return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); }

    public String issueAccess(Long userId, String username, int tokenVersion,
                              Collection<String> roles, Collection<String> permissions) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("u", username)
                .claim("tv", tokenVersion)
                .claim("r", roles)
                .claim("p", permissions)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTtl * 1000))
                .signWith(key())
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key()).build().parseSignedClaims(token).getPayload();
    }
}
