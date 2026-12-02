package com.abc.icbtc.service.ai;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * LLM observability: call counts, failures, latency and token usage
 * per model, exported as Micrometer meters ({@code icbtc.llm.calls},
 * {@code icbtc.llm.tokens}, {@code icbtc.llm.latency}) and summarised for the
 * Administration page through {@code GET /api/v1/system/ai-usage}, including
 * an estimated cost from the per-million-token prices below.
 */
@Component
public class AiUsageMetrics {

    /** Indicative list prices in USD per million tokens (input, output). Estimates only. */
    private static final double INPUT_PRICE_PER_M = 0.30;
    private static final double OUTPUT_PRICE_PER_M = 2.50;

    private final MeterRegistry registry;
    private final Map<String, ModelStats> stats = new ConcurrentHashMap<>();

    public AiUsageMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    private static final class ModelStats {
        final AtomicLong calls = new AtomicLong();
        final AtomicLong failures = new AtomicLong();
        final AtomicLong promptTokens = new AtomicLong();
        final AtomicLong completionTokens = new AtomicLong();
        final AtomicLong totalMillis = new AtomicLong();
    }

    public void recordSuccess(String purpose, String model, Duration latency, long promptTokens,
                              long completionTokens) {
        ModelStats s = stats.computeIfAbsent(model, k -> new ModelStats());
        s.calls.incrementAndGet();
        s.promptTokens.addAndGet(Math.max(0, promptTokens));
        s.completionTokens.addAndGet(Math.max(0, completionTokens));
        s.totalMillis.addAndGet(latency.toMillis());
        registry.counter("icbtc.llm.calls", "model", model, "purpose", purpose, "outcome", "success").increment();
        registry.counter("icbtc.llm.tokens", "model", model, "kind", "prompt").increment(Math.max(0, promptTokens));
        registry.counter("icbtc.llm.tokens", "model", model, "kind", "completion")
                .increment(Math.max(0, completionTokens));
        Timer.builder("icbtc.llm.latency").tag("model", model).register(registry).record(latency);
    }

    public void recordFailure(String purpose, String model, String errorType) {
        stats.computeIfAbsent(model, k -> new ModelStats()).failures.incrementAndGet();
        registry.counter("icbtc.llm.calls", "model", model, "purpose", purpose, "outcome", "failure",
                "error", errorType).increment();
    }

    /** Per-model summary for the admin page. */
    public Map<String, Object> summary() {
        Map<String, Object> models = new LinkedHashMap<>();
        double totalCost = 0;
        long totalCalls = 0;
        for (Map.Entry<String, ModelStats> e : stats.entrySet()) {
            ModelStats s = e.getValue();
            double cost = s.promptTokens.get() / 1_000_000.0 * INPUT_PRICE_PER_M
                    + s.completionTokens.get() / 1_000_000.0 * OUTPUT_PRICE_PER_M;
            totalCost += cost;
            totalCalls += s.calls.get();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("calls", s.calls.get());
            m.put("failures", s.failures.get());
            m.put("promptTokens", s.promptTokens.get());
            m.put("completionTokens", s.completionTokens.get());
            m.put("avgLatencyMs", s.calls.get() == 0 ? 0 : s.totalMillis.get() / s.calls.get());
            m.put("estimatedCostUsd", Math.round(cost * 10000.0) / 10000.0);
            models.put(e.getKey(), m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalCalls", totalCalls);
        out.put("estimatedCostUsd", Math.round(totalCost * 10000.0) / 10000.0);
        out.put("pricingNote", "Estimate at $" + INPUT_PRICE_PER_M + "/M input and $" + OUTPUT_PRICE_PER_M
                + "/M output tokens; check current Google AI pricing.");
        out.put("models", models);
        return out;
    }
}
