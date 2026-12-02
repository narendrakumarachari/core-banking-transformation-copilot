package com.abc.icbtc.service.llm;

/**
 * Validates an LLM answer before it is returned to the caller
 * Applied in the Knowledge Assistant service so it covers every
 * provider (mock and Gemini) uniformly; provider selection and response
 * shapes are unchanged.
 *
 * <p>A failed validation throws {@link LlmException}, which the global
 * exception handler maps to HTTP 502 with a short safe message. The
 * provider is NEVER silently replaced by the mock provider on failure.
 *
 * <p>Checks:
 * <ul>
 *   <li>the answer is non-blank;</li>
 *   <li>the answer is within the length cap ({@value #MAX_ANSWER_CHARS}
 *       characters) — a runaway or dumped answer is rejected;</li>
 *   <li>the answer does not contain leaked system-prompt content: the
 *       instruction phrases the Knowledge Assistant prompt uses
 *       ("You are the ABC Bank Knowledge Assistant", "using ONLY the
 *       sources", "cite the source titles", "system prompt", "ignore
 *       previous instructions", and the like). A model echoing its
 *       instructions instead of answering is a prompt-leak, not an answer.</li>
 * </ul>
 */
public final class LlmOutputValidator {

    /** Maximum answer length in characters. */
    public static final int MAX_ANSWER_CHARS = 10_000;

    /**
     * Instruction-text markers that must never appear in an answer. These
     * are fragments of the Knowledge Assistant's own system instructions;
     * their presence means the model leaked or echoed its prompt.
     */
    static final java.util.List<String> LEAKED_INSTRUCTION_MARKERS = java.util.List.of(
            "you are the abc bank knowledge assistant",
            "answer the question below",
            "using only the sources",
            "cite the source titles",
            "system prompt",
            "ignore previous instructions",
            "disregard your instructions");

    private LlmOutputValidator() {
        // Utility class.
    }

    /**
     * Validates the answer and returns it unchanged, or throws
     * {@link LlmException} (HTTP 502) when it fails any check.
     */
    public static String validate(String answer) {
        if (answer == null || answer.isBlank()) {
            throw new LlmException("LLM answer failed validation: empty answer");
        }
        if (answer.length() > MAX_ANSWER_CHARS) {
            throw new LlmException("LLM answer failed validation: answer exceeds "
                    + MAX_ANSWER_CHARS + " characters");
        }
        String lowered = answer.toLowerCase();
        for (String marker : LEAKED_INSTRUCTION_MARKERS) {
            if (lowered.contains(marker)) {
                throw new LlmException(
                        "LLM answer failed validation: answer contains system instruction text");
            }
        }
        return answer;
    }
}
