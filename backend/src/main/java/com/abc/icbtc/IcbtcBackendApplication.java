package com.abc.icbtc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Intelligent Core Banking Transformation Copilot (ICBTC) — backend.
 *
 * scope: foundation, JWT authentication, role-based access control,
 * audit logging and the transformation dashboard API. AI agents, RAG, data
 * migration and the banking domain modules arrive in later phases.
 *
 * <p>Spring AI's OpenAI auto-configurations are excluded:
 * they would try to build an OpenAI client from {@code spring.ai.openai.*}
 * properties at startup even on the mock (default) provider, where no API
 * key exists. The Gemini provider builds its ChatModel programmatically
 * in {@code GeminiLlmProvider} instead, only when the gemini provider is
 * selected and a key is configured.
 */
@SpringBootApplication(exclude = {
        org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration.class,
        org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration.class,
        org.springframework.ai.model.openai.autoconfigure.OpenAiImageAutoConfiguration.class,
        org.springframework.ai.model.openai.autoconfigure.OpenAiAudioSpeechAutoConfiguration.class,
        org.springframework.ai.model.openai.autoconfigure.OpenAiAudioTranscriptionAutoConfiguration.class,
        org.springframework.ai.model.openai.autoconfigure.OpenAiModerationAutoConfiguration.class
})
public class IcbtcBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(IcbtcBackendApplication.class, args);
    }
}
