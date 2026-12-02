package com.abc.icbtc.security;

import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * In-memory token-bucket rate limiter. No new dependency:
 * one bucket per key, refilled continuously at the configured rate, so a
 * burst up to the full per-minute allowance is possible but sustained
 * traffic above the rate is throttled.
 *
 * <ul>
 *   <li>Login: {@code icbtc.rate-limit.login-per-minute} attempts per
 *       minute per client IP (default 5) — brute-force protection on
 *       {@code POST /api/v1/auth/login}.</li>
 *   <li>Knowledge ask: {@code icbtc.rate-limit.ask-per-minute} per minute
 *       per authenticated user (default 30) on
 *       {@code POST /api/v1/knowledge/ask}.</li>
 * </ul>
 *
 * <p>Buckets live in memory and are lost on restart, which is acceptable
 * for a demo deployment; a distributed deployment would need a shared
 * store. The {@link #clear()} method exists for tests.
 */
@Service
public class RateLimiter {

    private final int loginPerMinute;
    private final int askPerMinute;
    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();

    public RateLimiter(
            @Value("${icbtc.rate-limit.login-per-minute:5}") int loginPerMinute,
            @Value("${icbtc.rate-limit.ask-per-minute:30}") int askPerMinute) {
        this.loginPerMinute = loginPerMinute;
        this.askPerMinute = askPerMinute;
    }

    /** One login attempt for the given client IP; false when rate-limited. */
    public boolean tryAcquireLogin(String clientIp) {
        return tryAcquire("login:" + clientIp, loginPerMinute);
    }

    /** One knowledge-ask attempt for the given user (or IP fallback key). */
    public boolean tryAcquireAsk(String userKey) {
        return tryAcquire("ask:" + userKey, askPerMinute);
    }

    /** Drops all buckets. Used by tests to isolate rate-limit scenarios. */
    public void clear() {
        buckets.clear();
    }

    private boolean tryAcquire(String key, int capacity) {
        return buckets.computeIfAbsent(key, k -> new TokenBucket(capacity)).tryConsume();
    }

    /** A single token bucket: capacity tokens, refilled at capacity/minute. */
    static final class TokenBucket {

        private final double capacity;
        private double tokens;
        private long lastRefillNanos;

        TokenBucket(double capacity) {
            this.capacity = capacity;
            this.tokens = capacity;
            this.lastRefillNanos = System.nanoTime();
        }

        synchronized boolean tryConsume() {
            refill();
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }

        private void refill() {
            long now = System.nanoTime();
            double elapsedMinutes = (now - lastRefillNanos) / 60_000_000_000.0;
            if (elapsedMinutes > 0) {
                tokens = Math.min(capacity, tokens + elapsedMinutes * capacity);
                lastRefillNanos = now;
            }
        }
    }
}
