package com.botree.admin.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.botree.admin.exception.ApiErrorWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-IP rate limit on the login endpoint.
 * Tunable via {@code security.login.rate-per-minute}. 429 on exhaustion.
 *
 * Buckets are tracked per source IP with last-touch timestamps so the map
 * can be reaped by {@link #evictIdle()} (runs every 10 minutes by default).
 */
@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {

    @Value("${security.login.rate-per-minute:5}") private int perMinute;
    @Value("${security.login.path:/api/v1/auth/login}") private String loginPath;
    @Value("${security.login.bucket-idle-minutes:30}") private int idleMinutes;

    private final ApiErrorWriter errorWriter;
    private final Map<String, Entry> buckets = new ConcurrentHashMap<>();

    public LoginRateLimitFilter(final ApiErrorWriter errorWriterIn) {
        this.errorWriter = errorWriterIn;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws jakarta.servlet.ServletException, IOException {
        if (!loginPath.equals(req.getRequestURI())) { chain.doFilter(req, res); return; }

        String key = clientIp(req);
        Entry e = buckets.computeIfAbsent(key, k -> new Entry(newBucket()));
        e.touched = Instant.now();

        if (e.bucket.tryConsume(1)) chain.doFilter(req, res);
        else errorWriter.write(req, res, HttpStatus.TOO_MANY_REQUESTS,
                "Too many login attempts. Please wait a minute and try again.",
                "LoginRateLimit");
    }

    @Scheduled(fixedDelay = 10 * 60 * 1000L)
    public void evictIdle() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(idleMinutes));
        for (Iterator<Map.Entry<String, Entry>> it = buckets.entrySet().iterator(); it.hasNext();) {
            if (it.next().getValue().touched.isBefore(cutoff)) it.remove();
        }
    }

    private Bucket newBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(perMinute).refillGreedy(perMinute, Duration.ofMinutes(1)).build())
                .build();
    }

    private String clientIp(HttpServletRequest r) {
        String xf = r.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            String[] parts = xf.split(",");
            if (parts.length > 0 && !parts[0].isBlank()) return parts[0].trim();
        }
        return r.getRemoteAddr();
    }

    private static class Entry {
        final Bucket bucket;
        volatile Instant touched = Instant.now();
        Entry(Bucket b) { this.bucket = b; }
    }
}
