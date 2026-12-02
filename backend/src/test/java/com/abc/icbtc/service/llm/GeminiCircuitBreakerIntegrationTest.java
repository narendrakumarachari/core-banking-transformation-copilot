package com.abc.icbtc.service.llm;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * the circuit breaker is wired into the Gemini provider —
 * after repeated model failures the provider stops calling the model at
 * all (Mockito verifies the call count) and fails fast with the breaker
 * message instead of a generic provider failure.
 */
class GeminiCircuitBreakerIntegrationTest {

    @Test
    void repeatedModelFailuresTripTheBreakerAndStopCallingTheModel() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new RuntimeException("upstream down"));
        GeminiLlmProvider provider = new GeminiLlmProvider(
                "gemini-2.0-flash", "test-key", new ObjectMapper(), chatModel, null);
        List<RetrievedChunk> context = List.of(
                new RetrievedChunk(1L, 1L, "Savings Account guide", "seed",
                        "Savings Account interest is 3.25%.", 0.9));

        for (int i = 0; i < LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD; i++) {
            assertThrows(LlmException.class, () -> provider.generate("What is the rate?", context));
        }
        // The breaker is open now: this call must fail WITHOUT touching the
        // model again, and must say so.
        LlmException open = assertThrows(LlmException.class,
                () -> provider.generate("What is the rate?", context));
        assertTrue(open.getMessage().contains("circuit breaker is open"),
                "expected breaker-open message, got: " + open.getMessage());
        verify(chatModel, times(LlmCircuitBreaker.DEFAULT_FAILURE_THRESHOLD))
                .call(any(Prompt.class));
    }
}
