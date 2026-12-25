package com.example.vinguyen.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window Rate Limiter for seller phone/Zalo contact reveals (US08: max 10 requests / minute / account).
 */
@Component
public class PhoneRevealRateLimiter {

    private static final long WINDOW_MILLIS = 60_000L;
    private final int maxRequestsPerMinute;
    private final ConcurrentHashMap<Long, Deque<Long>> userTimestamps = new ConcurrentHashMap<>();

    public PhoneRevealRateLimiter(
            @Value("${unitrade.ratelimit.phone-reveal-per-minute:10}") int maxRequestsPerMinute) {
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    public RateLimitResult tryAcquire(Long userId) {
        long now = Instant.now().toEpochMilli();
        Deque<Long> timestamps = userTimestamps.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MILLIS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                long retryAfterSeconds = Math.max(1, (WINDOW_MILLIS - (now - timestamps.peekFirst())) / 1000L);
                return new RateLimitResult(false, 0, maxRequestsPerMinute, retryAfterSeconds);
            }
            timestamps.addLast(now);
            int remaining = maxRequestsPerMinute - timestamps.size();
            return new RateLimitResult(true, remaining, maxRequestsPerMinute, 0);
        }
    }

    public void resetForUser(Long userId) {
        userTimestamps.remove(userId);
    }

    public record RateLimitResult(boolean allowed, int remaining, int limit, long retryAfterSeconds) {}
}
