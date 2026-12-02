package com.abc.icbtc.service.llm;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Deterministic, extractive mock LLM. No network, no model: the answer is
 * composed exclusively from the retrieved chunks, quoting their excerpts
 * under the source document titles. If there is no context, it says so
 * instead of inventing an answer. Every answer is labelled demo/mock by
 * the caller.
 */
@Component
public class MockLlmProvider implements LlmProvider {

    private static final int MAX_EXCERPT_CHARS = 400;

    @Override
    public String providerId() {
        return "mock";
    }

    @Override
    public String model() {
        return "icbtc-mock-llm-1";
    }

    @Override
    public String generate(String question, List<RetrievedChunk> context) {
        if (context == null || context.isEmpty()) {
            return "I could not find any relevant information in the ABC Bank "
                    + "knowledge base for that question. Please rephrase your "
                    + "question or ask about a documented topic, such as the "
                    + "Savings Account, payment failures, loan origination, "
                    + "data migration, the nightly batch, or KYC onboarding.";
        }
        StringBuilder answer = new StringBuilder(
                "According to the ABC Bank knowledge base:\n\n");
        for (RetrievedChunk chunk : context) {
            String excerpt = chunk.excerpt();
            if (excerpt.length() > MAX_EXCERPT_CHARS) {
                excerpt = excerpt.substring(0, MAX_EXCERPT_CHARS).trim() + "…";
            }
            answer.append("• ").append(chunk.documentTitle()).append(": ")
                    .append(excerpt).append("\n\n");
        }
        answer.append("This answer was generated from the cited sources only. "
                + "Verify it against the source documents before acting on it.");
        return answer.toString().trim();
    }
}
