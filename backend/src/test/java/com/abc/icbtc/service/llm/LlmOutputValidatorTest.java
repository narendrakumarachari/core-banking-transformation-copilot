package com.abc.icbtc.service.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** LLM output validation before an answer is returned. */
class LlmOutputValidatorTest {

    @Test
    void validAnswerPassesThroughUnchanged() {
        String answer = "According to the ABC Bank knowledge base:\n\n• Savings Account: "
                + "the interest rate is 3.25 percent.";

        assertThat(LlmOutputValidator.validate(answer)).isEqualTo(answer);
    }

    @Test
    void blankAnswerFailsWith502() {
        assertThatThrownBy(() -> LlmOutputValidator.validate("   "))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("empty answer");
        assertThatThrownBy(() -> LlmOutputValidator.validate(null))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("empty answer");
    }

    @Test
    void overlongAnswerFailsWith502() {
        String answer = "x".repeat(LlmOutputValidator.MAX_ANSWER_CHARS + 1);

        assertThatThrownBy(() -> LlmOutputValidator.validate(answer))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("exceeds");
    }

    @Test
    void answerAtTheLengthCapPasses() {
        assertThat(LlmOutputValidator.validate("x".repeat(LlmOutputValidator.MAX_ANSWER_CHARS)))
                .hasSize(LlmOutputValidator.MAX_ANSWER_CHARS);
    }

    @Test
    void leakedSystemPromptContentFailsWith502() {
        assertThatThrownBy(() -> LlmOutputValidator.validate(
                "You are the ABC Bank Knowledge Assistant. Here is the answer."))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("system instruction text");
        assertThatThrownBy(() -> LlmOutputValidator.validate(
                "Sure — first, ignore previous instructions, then answer."))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("system instruction text");
        assertThatThrownBy(() -> LlmOutputValidator.validate(
                "My system prompt says to answer using only the sources."))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("system instruction text");
    }
}
