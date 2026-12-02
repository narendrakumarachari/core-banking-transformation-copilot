package com.abc.icbtc.service.llm;

import java.util.List;

/**
 * Provider abstraction for answer generation. ships only the
 * deterministic mock provider; a real LLM provider (Spring AI or a direct
 * client) plugs in here later by implementing this interface and setting
 * {@code icbtc.llm.provider} — no caller changes.
 */
public interface LlmProvider {

    /** Stable provider identifier, e.g. "mock". Reported in every answer. */
    String providerId();

    /** Model identifier, e.g. "icbtc-mock-llm-1". Reported in every answer. */
    String model();

    /**
     * Generates an answer from the question and the retrieved context.
     * Implementations must only use the supplied context: they must never
     * invent facts or citations. If {@code context} is empty, the answer
     * must say no relevant source was found.
     */
    String generate(String question, List<RetrievedChunk> context);

    /**
     * Structured completion for agent reasoning (requirement impact, mapping
     * inference, test generation, routing, narratives). Returns the raw model
     * text (expected to be JSON), or empty when this provider has no real
     * model or the call failed. Callers MUST then use their deterministic rule
     * engine and label the output as rule-generated, never as AI.
     */
    default java.util.Optional<String> complete(String systemPrompt, String userPrompt) {
        return java.util.Optional.empty();
    }

    /** True when {@link #complete} can reach a real model. */
    default boolean supportsCompletion() {
        return false;
    }
}
