package com.abc.icbtc.service.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/**
 * unit tests for the Gemini circuit breaker. A mutable
 * clock stands in for the 60-second open window so no test sleeps.
 */
class LlmCircuitBreakerTest {

    /** A clock whose instant the test advances by hand. */
    private static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @Test
    void closedBreakerPassesCallsThrough() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        assertEquals("ok", breaker.execute(() -> "ok"));
        assertEquals(LlmCircuitBreaker.State.CLOSED, breaker.state());
    }

    @Test
    void threeConsecutiveFailuresOpenTheBreaker() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        for (int i = 0; i < LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD; i++) {
            assertThrows(RuntimeException.class,
                    () -> breaker.execute(() -> {
                        throw new RuntimeException("boom");
                    }));
        }
        assertEquals(LlmCircuitBreaker.State.OPEN, breaker.state());
    }

    @Test
    void openBreakerFailsFastWithoutCallingTheSupplier() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        for (int i = 0; i < LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD; i++) {
            assertThrows(RuntimeException.class,
                    () -> breaker.execute(() -> {
                        throw new RuntimeException("boom");
                    }));
        }
        LlmException thrown = assertThrows(LlmException.class,
                () -> breaker.execute(() -> {
                    throw new AssertionError("supplier must not run while open");
                }));
        assertTrue(thrown.getMessage().contains("circuit breaker is open"));
    }

    @Test
    void successResetsTheFailureCount() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        assertThrows(RuntimeException.class,
                () -> breaker.execute(() -> {
                    throw new RuntimeException("boom");
                }));
        assertThrows(RuntimeException.class,
                () -> breaker.execute(() -> {
                    throw new RuntimeException("boom");
                }));
        assertEquals("ok", breaker.execute(() -> "ok"));
        assertEquals(LlmCircuitBreaker.State.CLOSED, breaker.state());
        // Two more failures must not trip it now that the count reset.
        assertThrows(RuntimeException.class,
                () -> breaker.execute(() -> {
                    throw new RuntimeException("boom");
                }));
        assertThrows(RuntimeException.class,
                () -> breaker.execute(() -> {
                    throw new RuntimeException("boom");
                }));
        assertEquals(LlmCircuitBreaker.State.CLOSED, breaker.state());
    }

    @Test
    void probeAfterOpenWindowClosesBreakerOnSuccess() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-22T00:00:00Z"));
        LlmCircuitBreaker breaker = new LlmCircuitBreaker(
                LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD,
                LlmCircuitBreaker.DEFAULT_OPEN_DURATION_MS, clock);
        for (int i = 0; i < LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD; i++) {
            assertThrows(RuntimeException.class,
                    () -> breaker.execute(() -> {
                        throw new RuntimeException("boom");
                    }));
        }
        assertEquals(LlmCircuitBreaker.State.OPEN, breaker.state());
        clock.advance(Duration.ofMillis(LlmCircuitBreaker.DEFAULT_OPEN_DURATION_MS + 1));
        assertEquals("ok", breaker.execute(() -> "ok"));
        assertEquals(LlmCircuitBreaker.State.CLOSED, breaker.state());
    }

    @Test
    void probeAfterOpenWindowReopensBreakerOnFailure() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-22T00:00:00Z"));
        LlmCircuitBreaker breaker = new LlmCircuitBreaker(
                LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD,
                LlmCircuitBreaker.DEFAULT_OPEN_DURATION_MS, clock);
        for (int i = 0; i < LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD; i++) {
            assertThrows(RuntimeException.class,
                    () -> breaker.execute(() -> {
                        throw new RuntimeException("boom");
                    }));
        }
        clock.advance(Duration.ofMillis(LlmCircuitBreaker.DEFAULT_OPEN_DURATION_MS + 1));
        assertThrows(RuntimeException.class,
                () -> breaker.execute(() -> {
                    throw new RuntimeException("boom again");
                }));
        assertEquals(LlmCircuitBreaker.State.OPEN, breaker.state());
    }
}
