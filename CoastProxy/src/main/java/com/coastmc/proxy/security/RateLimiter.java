package com.coastmc.proxy.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sliding-window login rate limiter used for IP-based join-flood protection. */
public final class RateLimiter {
    private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();

    /** Records an attempt; returns false when the limit is exceeded. */
    public boolean allow(String key, int maxPerMinute) {
        long now = System.currentTimeMillis();
        Deque<Long> window = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < now - 60_000L) window.pollFirst();
            if (window.size() >= maxPerMinute) return false;
            window.addLast(now);
            return true;
        }
    }

    public void clear(String key) { attempts.remove(key); }
    public void cleanup() {
        long cutoff = System.currentTimeMillis() - 120_000L;
        attempts.forEach((key, window) -> {
            synchronized (window) { while (!window.isEmpty() && window.peekFirst() < cutoff) window.pollFirst(); }
            if (window.isEmpty()) attempts.remove(key);
        });
    }
}
