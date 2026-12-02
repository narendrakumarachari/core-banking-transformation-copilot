package com.abc.icbtc.service.llm;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Minimal circuit breaker for the real (Gemini) LLM provider
 * non-functional: circuit breaker). No extra dependency: the
 * behaviour is small enough to implement directly and pin with unit tests.
 *
 * <p>After {@code failureThreshold} consecutive failed calls the breaker
 * opens and further calls fail fast with {@link LlmException} instead of
 * hitting the network, for {@code openDurationMs}. One probe call is then
 * allowed (half-open); if it succeeds the breaker closes, if it fails it
 * re-opens. The mock provider never goes through this breaker — it makes
 * no network calls. A {@code Clock} is injected so tests can advance time
 * without sleeping.
 */
public class LlmCircuitBreaker {

    /** Consecutive failures that trip the breaker. */
    public static final int DEFAULT_FAILURE_THRESHOLD = 3;

    /** How long the breaker stays open before a probe is allowed (60s). */
    public static final long DEFAULT_OPEN_DURATION_MS = 60_000L;

    public enum State {
        CLOSED, OPEN, HALF_OPEN
    }

    private final int failureThreshold;
    private final long openDurationMs;
    private final Clock clock;
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private volatile State state = State.CLOSED;
    private volatile long openedAtMillis = 0L;

    public LlmCircuitBreaker() {
        this(DEFAULT_FAILURE_THRESHOLD, DEFAULT_OPEN_DURATION_MS, Clock.systemUTC());
    }

    public LlmCircuitBreaker(int failureThreshold, long openDurationMs, Clock clock) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be >= 1");
        }
        if (openDurationMs < 1) {
            throw new IllegalArgumentException("openDurationMs must be >= 1");
        }
        this.failureThreshold = failureThreshold;
        this.openDurationMs = openDurationMs;
        this.clock = clock;
    }

    /** Current state (for tests and diagnostics). */
    public State state() {
        return state;
    }

    /**
     * Runs {@code call} under the breaker. On failure the failure count
     * rises and the original exception is rethrown unchanged; when the
     * breaker is open the call is not attempted and an
     * {@link LlmException} is thrown instead.
     */
    public synchronized <T> T execute(Supplier<T> call) {
        long now = clock.millis();
        if (state == State.OPEN) {
            if (now - openedAtMillis >= openDurationMs) {
                state = State.HALF_OPEN;
            } else {
                throw new LlmException("Gemini circuit breaker is open: too many "
                        + "recent failures; try again later");
            }
        }
        try {
            T result = call.get();
            consecutiveFailures.set(0);
            state = State.CLOSED;
            return result;
        } catch (RuntimeException ex) {
            int failures = consecutiveFailures.incrementAndGet();
            if (failures >= failureThreshold) {
                state = State.OPEN;
                openedAtMillis = now;
            }
            throw ex;
        }
    }
}
