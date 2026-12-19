package com.botree.admin.security;

import com.botree.admin.repository.AppUserRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small per-user cache of token_version with short TTL. Avoids hitting the DB
 * on every authenticated request while still honouring revocations within
 * seconds. Bumping a user's token_version evicts the entry.
 */
@Component
@RequiredArgsConstructor
public class TokenVersionCache {

    private final AppUserRepo users;

    private final Map<Long, Entry> cache = new ConcurrentHashMap<>();
    private static final long TTL_MS = 30_000;

    public int current(Long userId) {
        Entry e = cache.get(userId);
        if (e != null && e.at + TTL_MS > System.currentTimeMillis()) return e.version;
        int fresh = users.findById(userId).map(u -> u.getTokenVersion()).orElse(-1);
        cache.put(userId, new Entry(fresh, System.currentTimeMillis()));
        return fresh;
    }

    public void evict(Long userId) { cache.remove(userId); }

    private record Entry(int version, long at) {}
}
