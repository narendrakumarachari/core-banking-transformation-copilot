package com.abc.icbtc.service.ai;

import com.abc.icbtc.service.llm.LlmProvider;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The single entry point agents use to ask the LLM for structured reasoning
 * (gaps A1, A9). Every call:
 * <ol>
 *   <li>loads a versioned prompt template from {@code prompts/} (the
 *       prompt version is recorded on every output);</li>
 *   <li>goes through {@link LlmProvider#complete}, which PII-redacts the input
 *       and applies the model fallback chain and circuit breaker;</li>
 *   <li>parses the JSON answer into the caller's type. A missing provider, a
 *       failed call or unparseable output returns empty, and the caller then
 *       uses its deterministic rule engine and labels the result
 *       {@link Provenance#rules rule-generated}. AI output is never invented.</li>
 * </ol>
 * Callers still validate the parsed value deterministically (e.g. systems
 * must exist in the inventory, citations must be retrieved documents).
 */
@Component
public class AiReasoner {

    private static final Logger log = LoggerFactory.getLogger(AiReasoner.class);

    private final LlmProvider llmProvider;
    private final ObjectMapper mapper;

    public AiReasoner(LlmProvider llmProvider, ObjectMapper objectMapper) {
        this.llmProvider = llmProvider;
        this.mapper = objectMapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    /** Who produced an output: the LLM (with model and prompt version) or the rule engine. */
    public record Provenance(String generatedBy, String provider, String model, String version) {
        public static Provenance rules(String ruleSet) {
            return new Provenance("RULE_ENGINE", "rules", "deterministic", ruleSet);
        }

        public boolean ai() {
            return "LLM".equals(generatedBy);
        }

        public String label() {
            return ai() ? "AI-generated (" + provider + "/" + model + ", prompt " + version + ")"
                    : "Rule-generated (" + version + ")";
        }
    }

    public record Result<T>(T value, Provenance provenance) {
    }

    public boolean aiAvailable() {
        return llmProvider.supportsCompletion();
    }

    /**
     * Runs a versioned prompt. {@code promptName} is the file stem under
     * {@code prompts/}, e.g. {@code requirement-impact} loads
     * {@code requirement-impact-system.st}; {@code version} is recorded in the
     * provenance. {@code vars} are substituted into the user template as
     * {@code {name}} placeholders.
     */
    public <T> Optional<Result<T>> reason(String promptName, String version, Map<String, String> vars,
                                          Class<T> type) {
        if (!llmProvider.supportsCompletion()) {
            return Optional.empty();
        }
        String system = load(promptName + "-system.st");
        String user = load(promptName + "-user.st");
        for (Map.Entry<String, String> e : vars.entrySet()) {
            user = user.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
        }
        Optional<String> raw = llmProvider.complete(system, user);
        if (raw.isEmpty()) {
            return Optional.empty();
        }
        try {
            T value = mapper.readValue(stripFences(raw.get()), type);
            return Optional.of(new Result<>(value, new Provenance("LLM", llmProvider.providerId(),
                    llmProvider.model(), promptName + "@" + version)));
        } catch (IOException ex) {
            log.warn("LLM output for {} did not parse as {} ({}); using the rule engine",
                    promptName, type.getSimpleName(), ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    static String stripFences(String raw) {
        String s = raw.trim();
        if (s.startsWith("```")) {
            int first = s.indexOf('\n');
            int last = s.lastIndexOf("```");
            if (first > 0 && last > first) {
                s = s.substring(first + 1, last).trim();
            }
        }
        int brace = s.indexOf('{');
        int end = s.lastIndexOf('}');
        return brace >= 0 && end > brace ? s.substring(brace, end + 1) : s;
    }

    private static String load(String name) {
        try {
            return new String(new ClassPathResource("prompts/" + name).getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Missing prompt template prompts/" + name, ex);
        }
    }
}
