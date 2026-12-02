package com.abc.icbtc.service.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Spring AI Gemini provider — structured output parsing
 * (including the raw-text fallback) and the fail-fast / no-key behaviour.
 * No test here calls the real Google API: the ChatModel is a stub returning
 * canned responses, and the "key" is a dummy string.
 */
class GeminiLlmProviderTest {

    private static final List<RetrievedChunk> CONTEXT = List.of(
            new RetrievedChunk(1L, 10L, "Savings Guide", "guide.pdf",
                    "The Savings Account pays 3.25 percent interest.", 0.9));

    @Test
    void structuredJsonResponseIsParsedIntoAnswerAndConfidence() {
        ChatModel stub = stubModel(
                "{\"answer\": \"The Savings Account pays 3.25% [Savings Guide].\", \"confidence\": 0.82}");
        GeminiLlmProvider provider =
                new GeminiLlmProvider("gemini-2.0-flash", "dummy-key", new ObjectMapper(), stub, null);

        GeminiLlmProvider.StructuredResult result = provider.generateStructured("interest?", CONTEXT);

        assertThat(result.answer()).isEqualTo("The Savings Account pays 3.25% [Savings Guide].");
        assertThat(result.confidence()).isEqualTo(0.82);
        assertThat(provider.generate("interest?", CONTEXT))
                .isEqualTo("The Savings Account pays 3.25% [Savings Guide].");
    }

    @Test
    void unparseableResponseFallsBackToRawTextWithNullConfidence() {
        ChatModel stub = stubModel("The Savings Account pays 3.25 percent, plain and simple.");
        GeminiLlmProvider provider =
                new GeminiLlmProvider("gemini-2.0-flash", "dummy-key", new ObjectMapper(), stub, null);

        GeminiLlmProvider.StructuredResult result = provider.generateStructured("interest?", CONTEXT);

        // The raw model text is returned, never a fabricated structured value.
        assertThat(result.answer())
                .isEqualTo("The Savings Account pays 3.25 percent, plain and simple.");
        assertThat(result.confidence()).isNull();
    }

    @Test
    void emptyContextAnswersWithoutCallingTheModel() {
        ChatModel stub = failingModel();
        GeminiLlmProvider provider =
                new GeminiLlmProvider("gemini-2.0-flash", "dummy-key", new ObjectMapper(), stub, null);

        assertThat(provider.generate("nonsense?", List.of()))
                .startsWith("I could not find any relevant information");
    }

    @Test
    void providerWithoutAChatModelThrowsInsteadOfAnswering() {
        GeminiLlmProvider provider =
                new GeminiLlmProvider("gemini-2.0-flash", "", new ObjectMapper(), null, null);

        assertThatThrownBy(() -> provider.generate("interest?", CONTEXT))
                .isInstanceOf(LlmException.class);
    }

    @Test
    void createChatModelBuildsAnOpenAiCompatibleModelForGemini() {
        ChatModel model = GeminiLlmProvider.createChatModel("gemini-2.0-flash", "dummy-key");

        assertThat(model).isNotNull();
        assertThat(model.getDefaultOptions().getModel()).isEqualTo("gemini-2.0-flash");
    }

    @Test
    void providerIdentityIsGemini() {
        GeminiLlmProvider provider =
                new GeminiLlmProvider("gemini-2.0-flash", "dummy-key", new ObjectMapper(),
                        stubModel("{}"), null);
        assertThat(provider.providerId()).isEqualTo("gemini");
        assertThat(provider.model()).isEqualTo("gemini-2.0-flash");
    }

    @Test
    void retiredOrRateLimitedModelFallsThroughToTheNextModelInTheChain() {
        ChatModel down = prompt -> {
            throw new RuntimeException("404 model not found");
        };
        ChatModel up = stubModel("{\"answer\": \"3.25% [Savings Guide].\", \"confidence\": 0.9}");
        GeminiLlmProvider provider = new GeminiLlmProvider(
                List.of("gemini-old", "gemini-new"), "dummy-key", new ObjectMapper(),
                List.of(down, up), null);

        assertThat(provider.model()).isEqualTo("gemini-old");
        assertThat(provider.generate("interest?", CONTEXT)).isEqualTo("3.25% [Savings Guide].");
        // model() reports the model that actually answered, for the audit record.
        assertThat(provider.model()).isEqualTo("gemini-new");
    }

    @Test
    void everyModelFailingRaisesLlmExceptionWithoutLeakingDetails() {
        ChatModel down = prompt -> {
            throw new RuntimeException("secret request detail");
        };
        GeminiLlmProvider provider = new GeminiLlmProvider(
                List.of("a", "b"), "dummy-key", new ObjectMapper(), List.of(down, down), null);

        assertThatThrownBy(() -> provider.generate("interest?", CONTEXT))
                .isInstanceOf(LlmException.class)
                .hasMessageNotContaining("secret request detail");
    }

    @Test
    void modelIsGroundedOnTheFullChunkTextNotTheShortCitationPreview() {
        String fullText = "Intro. ".repeat(40) + "Failed payments are retried at 02:00 by job PAYRETRY.";
        List<RetrievedChunk> context = List.of(new RetrievedChunk(1L, 10L, "Batch Schedule", "batch.md",
                fullText.substring(0, 200) + "…", 0.9, fullText));
        StringBuilder seen = new StringBuilder();
        ChatModel capturing = prompt -> {
            seen.append(prompt.getContents());
            return new ChatResponse(List.of(new Generation(
                    new AssistantMessage("{\"answer\": \"ok\", \"confidence\": 0.9}"))));
        };
        new GeminiLlmProvider("m", "dummy-key", new ObjectMapper(), capturing, null)
                .generate("How are failed payments retried?", context);

        assertThat(seen.toString()).contains("PAYRETRY");
    }

    @Test
    void modelListIsParsedFromCommaSeparatedConfigWithDefaultsWhenBlank() {
        assertThat(GeminiLlmProvider.parseModels(" m1 , m2,,m1 ")).containsExactly("m1", "m2");
        assertThat(GeminiLlmProvider.parseModels("")).first().isEqualTo("gemini-3.6-flash");
    }

    private static ChatModel stubModel(String content) {
        return prompt -> new ChatResponse(
                List.of(new Generation(new AssistantMessage(content))));
    }

    private static ChatModel failingModel() {
        return prompt -> {
            throw new AssertionError("model must not be called with empty context");
        };
    }
}
