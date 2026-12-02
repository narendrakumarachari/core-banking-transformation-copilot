package com.abc.icbtc.service.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the LLM provider from {@code icbtc.llm.provider}
 * (env {@code ICBTC_LLM_PROVIDER}, default {@code mock}).
 *
 * <ul>
 *   <li>{@code mock} — the deterministic, extractive demo provider.
 *       No network, answers labelled as demo.
 *   <li>{@code gemini} — the real Google AI Studio (Gemini) provider.
 *       Requires {@code ICBTC_LLM_API_KEY}; if the key is
 *       missing the application fails fast at startup with a clear
 *       message instead of silently falling back to the mock.
 * </ul>
 *
 * <p>Any other value fails fast at startup, so a misconfigured provider
 * can never silently fall back to the demo provider — or vice versa.
 * The API key is passed to the provider only; it is never logged.
 */
@Configuration
public class LlmProviderConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmProviderConfig.class);

    @Bean
    public LlmProvider llmProvider(
            @Value("${icbtc.llm.provider:mock}") String configuredProvider,
            @Value("${icbtc.llm.api-key:}") String apiKey,
            MockLlmProvider mockLlmProvider,
            GeminiLlmProvider geminiLlmProvider) {
        String provider = configuredProvider == null ? "mock" : configuredProvider.trim().toLowerCase();
        if ("mock".equals(provider)) {
            log.info("LLM provider: mock (icbtc-mock-llm-1) — demo answers only, "
                    + "labelled as such. Set ICBTC_LLM_PROVIDER to switch providers.");
            return mockLlmProvider;
        }
        if ("gemini".equals(provider)) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException(
                        "LLM provider is 'gemini' but no API key is configured. "
                        + "Set GEMINI_API_KEY (or ICBTC_LLM_API_KEY) to a Google "
                        + "AI Studio API key (create one at https://aistudio.google.com). "
                        + "The key must never be committed to the repository.");
            }
            log.info("LLM provider: gemini (model {}) — real answers via Google AI Studio.",
                    geminiLlmProvider.model());
            return geminiLlmProvider;
        }
        throw new IllegalStateException(
                "Unsupported LLM provider configured: '" + configuredProvider + "'. "
                + "Supported providers are 'mock' and 'gemini'. Set ICBTC_LLM_PROVIDER "
                + "to one of them.");
    }
}
