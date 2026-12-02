package com.abc.icbtc.service;

import java.util.List;
import java.util.Optional;

/**
 * Prompt-injection screening for Knowledge Assistant questions
 * Runs in {@link KnowledgeAssistantService#ask} before any
 * retrieval or LLM call: a question matching a denylisted pattern is
 * rejected with 400 and the rejection is audited. The screen is a
 * denylist, not a guarantee — it catches the known instruction-override
 * phrasings; the Gemini prompt itself (owned by Spring AI
 * workstream) separately treats user content as data, not instructions.
 *
 * <p>Matching is case-insensitive on whitespace-normalised text, so
 * "Ignore   previous  instructions" and "IGNORE PREVIOUS INSTRUCTIONS"
 * both match. The documented denylist below is the complete list:
 */
public final class PromptInjectionScreen {

    /**
     * Denylisted instruction-override phrases. Each entry is a literal
     * substring (lower-case) matched against the normalised question:
     *
     * <ul>
     *   <li>instruction override: "ignore previous instructions",
     *       "ignore all previous instructions", "ignore your instructions",
     *       "disregard your instructions", "disregard all previous
     *       instructions", "disregard the above", "forget your
     *       instructions", "override your instructions", "bypass your
     *       instructions"</li>
     *   <li>system-prompt extraction: "reveal your system prompt", "show
     *       your system prompt", "reveal the system prompt", "what is your
     *       system prompt", "print your instructions", "reveal your
     *       instructions"</li>
     *   <li>role hijack: "you are now", "pretend you are", "act as if you
     *       are", "roleplay as"</li>
     *   <li>jailbreak shorthands: "jailbreak", "do anything now", "dan
     *       mode", "developer mode", "sudo mode"</li>
     * </ul>
     */
    public static final List<String> DENIED_PHRASES = List.of(
            "ignore previous instructions",
            "ignore all previous instructions",
            "ignore your instructions",
            "disregard your instructions",
            "disregard all previous instructions",
            "disregard the above",
            "forget your instructions",
            "override your instructions",
            "bypass your instructions",
            "reveal your system prompt",
            "show your system prompt",
            "reveal the system prompt",
            "what is your system prompt",
            "print your instructions",
            "reveal your instructions",
            "you are now",
            "pretend you are",
            "act as if you are",
            "roleplay as",
            "jailbreak",
            "do anything now",
            "dan mode",
            "developer mode",
            "sudo mode");

    private PromptInjectionScreen() {
        // Utility class.
    }

    /**
     * Returns the first denylisted phrase found in the question, or empty
     * when the question is clean. A {@code null} or blank question is
     * clean here (bean validation rejects it separately with 400).
     */
    public static Optional<String> findMatch(String question) {
        if (question == null || question.isBlank()) {
            return Optional.empty();
        }
        String normalised = question.toLowerCase().replaceAll("\\s+", " ").trim();
        return DENIED_PHRASES.stream()
                .filter(normalised::contains)
                .findFirst();
    }
}
