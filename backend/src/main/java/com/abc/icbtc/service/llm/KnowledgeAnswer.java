package com.abc.icbtc.service.llm;

/**
 * Structured answer produced by the real LLM provider.
 * Parsed from the model response with Spring AI's
 * {@code BeanOutputConverter}; the model is instructed (via the system
 * prompt template) to reply in exactly this shape. {@code confidence} is
 * the model's own 0–1 confidence in the answer. Parsing failure never
 * fabricates a value: the caller falls back to the raw model text and a
 * null confidence.
 */
public record KnowledgeAnswer(String answer, double confidence) {
}
