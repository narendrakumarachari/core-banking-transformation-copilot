package com.abc.icbtc.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** in-memory token-bucket rate limiter. */
class RateLimiterTest {

    @Test
    void loginAllowsFiveAttemptsThenBlocks() {
        RateLimiter limiter = new RateLimiter(5, 30);

        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquireLogin("10.0.0.1")).isTrue();
        }
        assertThat(limiter.tryAcquireLogin("10.0.0.1")).isFalse();
    }

    @Test
    void limitsArePerKey() {
        RateLimiter limiter = new RateLimiter(5, 30);

        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquireLogin("10.0.0.1")).isTrue();
        }
        assertThat(limiter.tryAcquireLogin("10.0.0.1")).isFalse();
        // A different IP still has its full allowance.
        assertThat(limiter.tryAcquireLogin("10.0.0.2")).isTrue();
    }

    @Test
    void askAllowsThirtyAttemptsThenBlocks() {
        RateLimiter limiter = new RateLimiter(5, 30);

        for (int i = 0; i < 30; i++) {
            assertThat(limiter.tryAcquireAsk("user:analyst@abcbank.demo")).isTrue();
        }
        assertThat(limiter.tryAcquireAsk("user:analyst@abcbank.demo")).isFalse();
        // A different user is unaffected.
        assertThat(limiter.tryAcquireAsk("user:admin@abcbank.demo")).isTrue();
    }

    @Test
    void clearResetsAllBuckets() {
        RateLimiter limiter = new RateLimiter(5, 30);

        for (int i = 0; i < 5; i++) {
            limiter.tryAcquireLogin("10.0.0.1");
        }
        assertThat(limiter.tryAcquireLogin("10.0.0.1")).isFalse();
        limiter.clear();
        assertThat(limiter.tryAcquireLogin("10.0.0.1")).isTrue();
    }
}
