package com.abc.icbtc.service.llm;

/**
 * The real LLM provider failed. Thrown by {@link GeminiLlmProvider} on a
 * non-2xx response or a missing/empty answer. The message is deliberately
 * short and safe: it never contains the API key or the raw provider
 * payload. Mapped to HTTP 502 by GlobalExceptionHandler. The provider
 * never silently falls back to the mock and never fabricates an answer.
 */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }
}
