package com.botree.admin.stream;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process pub/sub for Server-Sent Events. Each connected Flutter/web client
 * opens {@code GET /api/v1/stream/alerts} and we hold an {@link SseEmitter} per
 * socket; events fan out to all emitters registered for the matching user id.
 *
 * <p>This is a single-node hub — fine for one admin instance. If admin ever
 * scales horizontally, replace the in-memory map with Redis Pub/Sub + a per-pod
 * subscriber that forwards into local emitters.
 *
 * <p>A heartbeat ping goes out every 30s so proxies / load-balancers don't
 * idle-timeout the connection and Flutter's SSE client sees traffic.
 */
@Slf4j
@Service
public class RealtimeHub {

    private final Map<Long, Set<SseEmitter>> perUser = new ConcurrentHashMap<>();

    /** Register a new emitter for the signed-in user. Caller returns this from an SSE endpoint. */
    public SseEmitter register(Long userId) {
        // 0L = no server-side timeout; mobile stays connected while the app is open
        SseEmitter emitter = new SseEmitter(0L);
        perUser.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(emitter);
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(()    -> remove(userId, emitter));
        emitter.onError(err     -> remove(userId, emitter));
        try { emitter.send(SseEmitter.event().name("ready").data("ok")); }
        catch (IOException ignored) {}
        return emitter;
    }

    /** Fan-out to every emitter for one user. Silently drops broken connections. */
    public void publishToUser(Long userId, String event, Object data) {
        Set<SseEmitter> set = perUser.get(userId);
        if (set == null || set.isEmpty()) return;
        for (SseEmitter em : set) {
            try { em.send(SseEmitter.event().name(event).data(data)); }
            catch (Exception e) { remove(userId, em); }
        }
    }

    public void publishToUsers(Collection<Long> userIds, String event, Object data) {
        for (Long uid : userIds) publishToUser(uid, event, data);
    }

    /** True if that user has at least one open SSE socket right now. */
    public boolean isOnline(Long userId) {
        Set<SseEmitter> set = perUser.get(userId);
        return set != null && !set.isEmpty();
    }

    /** Keep connections alive through load-balancer idle timeouts. */
    @Scheduled(fixedDelay = 30_000)
    public void heartbeat() {
        for (Map.Entry<Long, Set<SseEmitter>> entry : perUser.entrySet()) {
            for (SseEmitter em : entry.getValue()) {
                try { em.send(SseEmitter.event().name("ping").data("")); }
                catch (Exception e) { remove(entry.getKey(), em); }
            }
        }
    }

    private void remove(Long userId, SseEmitter em) {
        Set<SseEmitter> set = perUser.get(userId);
        if (set != null) { set.remove(em); if (set.isEmpty()) perUser.remove(userId); }
    }
}
