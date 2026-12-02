package com.abc.icbtc.service.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Real LLM provider backed by Google AI Studio (Gemini), reached through
 * Spring AI instead of the direct {@code HttpClient} call
 * used. The provider abstraction ({@link LlmProvider}) is
 * unchanged, and so is the bean wiring: {@link LlmProviderConfig} still
 * selects this provider only for {@code icbtc.llm.provider=gemini} and
 * still fails fast at startup when {@code ICBTC_LLM_API_KEY} is missing.
 *
 * <p>How it works:
 * <ul>
 *   <li>Spring AI's OpenAI-compatible {@link ChatModel} is pointed at
 *       Gemini's OpenAI-compatible endpoint
 *       ({@code generativelanguage.googleapis.com/v1beta/openai/}) with the
 *       key from {@code icbtc.llm.api-key} (env {@code ICBTC_LLM_API_KEY}).
 *       The key is read here and nowhere else — it is NEVER logged, never
 *       included in a response, and never appears in an exception message.
 *   <li>The prompt comes from template FILES
 *       ({@code prompts/knowledge-answer-system.st} and
 *       {@code prompts/knowledge-answer-user.st}), never from inline string
 *       concatenation. The system instructions and the user content are
 *       separate messages: the question and the sources are passed as
 *       template variables into the user message only, so user-supplied
 *       text can never become part of the instruction block. (This is the
 *       structural half of the prompt-injection defence; input screening
 *       in the ask path is  work, not this class's.)
 *   <li>Structured output: the model is asked for a
 *       {@code {answer, confidence}} JSON object, parsed with Spring AI's
 *       {@link BeanOutputConverter}. If parsing fails, the raw model text
 *       is returned and the failure is logged — never silently fabricated,
 *       and the confidence is reported as absent rather than invented.
 *   <li>Tool calling: the {@link DocumentRetrievalTools} document-retrieval
 *       tool is registered on the ChatClient, so the model can call back
 *       into {@code RetrievalService} if the supplied context is
 *       insufficient. The ask path stays retrieval-first (chunks are
 *       retrieved and passed as context before the model is called); see
 *       {@link DocumentRetrievalTools} for why the tool exists alongside it.
 * </ul>
 *
 * <p>If there is no context, no API call is made: the answer says no
 * relevant source was found, exactly as the mock provider does. A failed
 * model call raises {@link LlmException} (mapped to HTTP 502); there is no
 * silent fallback to the mock provider and no fabricated answer.
 *
 * <p>The ChatModel is built only when an API key is present. Without a key
 * this bean still constructs (so the mock/default profile starts cleanly)
 * but {@link #generate} throws; in practice {@link LlmProviderConfig}
 * refuses to select this provider without a key, so that path is
 * unreachable in a running application.
 */
@Component
public class GeminiLlmProvider implements LlmProvider {

    /** Gemini's OpenAI-compatible endpoint (no model segment; Spring AI appends the chat path). */
    static final String GEMINI_OPENAI_BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/openai/";

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmProvider.class);
    private static final int MAX_EXCERPT_CHARS = 2000;
    private static final String SYSTEM_TEMPLATE = "prompts/knowledge-answer-system.st";
    private static final String USER_TEMPLATE = "prompts/knowledge-answer-user.st";

    /**
     * Default model chain, tried in order (same chain as the team's ChirpQuest
     * app): when a model is retired (404), rate-limited (429) or erroring, the
     * next one answers instead. Override with {@code ICBTC_LLM_MODEL}, a
     * comma-separated list.
     */
    static final String DEFAULT_MODELS =
            "gemini-3.6-flash,gemini-3.1-flash-lite,gemini-3.5-flash-lite,gemini-3.8-flash";

    private final List<String> models;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    /** One ChatModel per entry in {@link #models}, same order. Empty when no key. */
    private final List<ChatModel> chatModels;
    private final DocumentRetrievalTools retrievalTools;
    /** The model that produced the most recent answer (initially the first in the chain). */
    private volatile String activeModel;
    /** circuit breaker around the live Gemini call. */
    private final LlmCircuitBreaker circuitBreaker = new LlmCircuitBreaker();

    /** A model that refuses a call (quota, unknown model) is skipped for this long. */
    static final java.time.Duration MODEL_COOLDOWN = java.time.Duration.ofMinutes(10);
    private final java.util.Map<String, java.time.Instant> modelCooldown = new java.util.concurrent.ConcurrentHashMap<>();

    /** First 200 chars of the error, with anything that looks like an API key removed. */
    static String safeDetail(Throwable ex) {
        String m = String.valueOf(ex.getMessage()).replaceAll("(?i)(key=|bearer\\s+)[^\\s&\"]+", "$1<redacted>")
                .replaceAll("AIza[0-9A-Za-z_\\-]{20,}", "<redacted>");
        return m.length() > 200 ? m.substring(0, 200) + "..." : m;
    }

    @Autowired
    public GeminiLlmProvider(
            @Value("${icbtc.llm.model:" + DEFAULT_MODELS + "}") String model,
            @Value("${icbtc.llm.api-key:}") String apiKey,
            ObjectMapper objectMapper,
            @Autowired(required = false) DocumentRetrievalTools retrievalTools) {
        this(parseModels(model), apiKey, objectMapper,
                apiKey != null && !apiKey.isBlank()
                        ? parseModels(model).stream().map(m -> createChatModel(m, apiKey.trim())).toList()
                        : List.of(),
                retrievalTools);
    }

    /** Test constructor: callers supply a stub {@link ChatModel} for the first model. */
    GeminiLlmProvider(String model, String apiKey, ObjectMapper objectMapper,
                      ChatModel chatModel, DocumentRetrievalTools retrievalTools) {
        this(parseModels(model).subList(0, 1), apiKey, objectMapper,
                chatModel == null ? List.of() : List.of(chatModel), retrievalTools);
    }

    /** Test constructor for the fallback chain: one stub per model, same order. */
    GeminiLlmProvider(List<String> models, String apiKey, ObjectMapper objectMapper,
                      List<ChatModel> chatModels, DocumentRetrievalTools retrievalTools) {
        this.models = List.copyOf(models);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.objectMapper = objectMapper;
        this.chatModels = List.copyOf(chatModels);
        this.retrievalTools = retrievalTools;
        this.activeModel = this.models.get(0);
    }

    /** Splits a comma-separated model list; falls back to {@link #DEFAULT_MODELS} when blank. */
    static List<String> parseModels(String value) {
        String source = value == null || value.isBlank() ? DEFAULT_MODELS : value;
        List<String> parsed = java.util.Arrays.stream(source.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        return parsed.isEmpty() ? parseModels(DEFAULT_MODELS) : parsed;
    }

    /**
     * Builds the Spring AI ChatModel for Gemini's OpenAI-compatible
     * endpoint. Construction performs no network I/O, so this is safe to
     * call from tests with a dummy key.
     */
    static ChatModel createChatModel(String model, String apiKey) {
        // Per-model time limit (like ChirpQuest's GEMINI_TIMEOUTS): a slow or
        // stuck model gives up after PER_MODEL_TIMEOUT and the chain moves on.
        org.springframework.http.client.SimpleClientHttpRequestFactory requestFactory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(java.time.Duration.ofSeconds(5));
        requestFactory.setReadTimeout(PER_MODEL_TIMEOUT);
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(GEMINI_OPENAI_BASE_URL)
                .apiKey(apiKey)
                .restClientBuilder(org.springframework.web.client.RestClient.builder()
                        .requestFactory(requestFactory))
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(OpenAiChatOptions.builder().model(model).build())
                // No hidden retries with back-off (Spring AI's default retries up
                // to 10 times): the fallback chain is the retry strategy.
                .retryTemplate(org.springframework.retry.support.RetryTemplate.builder()
                        .maxAttempts(1).build())
                .build();
    }

    /** Read timeout for one model in the chain. */
    static final java.time.Duration PER_MODEL_TIMEOUT = java.time.Duration.ofSeconds(20);

    private com.abc.icbtc.service.ai.AiUsageMetrics usageMetrics;

    @Autowired(required = false)
    void setUsageMetrics(com.abc.icbtc.service.ai.AiUsageMetrics usageMetrics) {
        this.usageMetrics = usageMetrics;
    }

    @Override
    public boolean supportsCompletion() {
        return !chatModels.isEmpty();
    }

    /**
     * Structured completion for agent reasoning. The user prompt is PII-redacted
     * before it leaves the platform; the model chain and circuit breaker apply.
     * Any failure returns empty so the caller falls back to its rule engine.
     */
    @Override
    public java.util.Optional<String> complete(String systemPrompt, String userPrompt) {
        if (chatModels.isEmpty()) {
            return java.util.Optional.empty();
        }
        Prompt prompt = new Prompt(List.of(
                new org.springframework.ai.chat.messages.SystemMessage(systemPrompt),
                new org.springframework.ai.chat.messages.UserMessage(
                        com.abc.icbtc.service.ai.PiiRedactor.redact(userPrompt))));
        try {
            String text = circuitBreaker.execute(() -> callModelChain(prompt, false, "agent"));
            return text == null || text.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(text);
        } catch (Exception ex) {
            log.warn("Gemini structured completion failed ({}); caller uses its rule engine",
                    ex.getClass().getSimpleName());
            return java.util.Optional.empty();
        }
    }

    @Override
    public String providerId() {
        return "gemini";
    }

    @Override
    public String model() {
        return activeModel;
    }

    /** The full fallback chain, in the order models are tried. */
    public List<String> models() {
        return models;
    }

    @Override
    public String generate(String question, List<RetrievedChunk> context) {
        return generateStructured(question, context).answer();
    }

    /**
     * Generates a structured answer. {@code confidence} is the model's own
     * 0–1 confidence when the response parsed as
     * {@code {answer, confidence}}; it is {@code null} when the response
     * did not parse and the raw model text was used instead (the fallback
     * is logged, never silent), or 0.0 when there was no context.
     */
    public StructuredResult generateStructured(String question, List<RetrievedChunk> context) {
        if (context == null || context.isEmpty()) {
            return new StructuredResult(
                    "I could not find any relevant information in the ABC Bank "
                    + "knowledge base for that question. Please rephrase your "
                    + "question or ask about a documented topic, such as the "
                    + "Savings Account, payment failures, loan origination, "
                    + "data migration, the nightly batch, or KYC onboarding.",
                    0.0);
        }
        if (chatModels.isEmpty()) {
            throw new LlmException("Gemini provider is not configured: no API key. "
                    + "Set the ICBTC_LLM_API_KEY (or GEMINI_API_KEY) environment variable.");
        }
        BeanOutputConverter<KnowledgeAnswer> converter =
                new BeanOutputConverter<>(KnowledgeAnswer.class, objectMapper);
        Prompt prompt = buildPrompt(question, context, converter.getFormat());
        String raw;
        try {
            // the live model call runs behind the circuit
            // breaker — repeated failures fail fast instead of hammering
            // the Gemini endpoint. (Retries already exist in the
            // orchestration layer, DefaultOrchestrator.invokeWithRetry.)
            // Inside one breaker call, the model chain is tried in order, so a
            // retired or rate-limited model falls through to the next one.
            raw = circuitBreaker.execute(() -> callModelChain(prompt));
        } catch (LlmException ex) {
            // The circuit breaker reports its own state; do not re-wrap it
            // as a generic provider failure or the "open" signal is lost.
            throw ex;
        } catch (Exception ex) {
            // Only the exception type is reported: the message could
            // contain request details and must never reach the client.
            throw new LlmException("Gemini request failed: " + ex.getClass().getSimpleName());
        }
        if (raw == null || raw.isBlank()) {
            throw new LlmException("Gemini API returned no answer text");
        }
        try {
            KnowledgeAnswer structured = converter.convert(raw);
            double confidence = structured.confidence();
            Double clamped = Double.isNaN(confidence) ? null
                    : Math.min(1.0, Math.max(0.0, confidence));
            log.info("Gemini structured answer parsed (confidence={})", clamped);
            return new StructuredResult(structured.answer(), clamped);
        } catch (Exception ex) {
            log.warn("Gemini response did not parse as structured {{answer, confidence}} "
                    + "({}); returning the raw model text instead, with no confidence value.",
                    ex.getClass().getSimpleName());
            return new StructuredResult(raw.trim(), null);
        }
    }

    /**
     * Calls each model in the chain until one answers. Only the exception
     * type is logged (messages could carry request details). If every model
     * fails, the last failure is rethrown for the caller to map.
     */
    private String callModelChain(Prompt prompt) {
        return callModelChain(prompt, true, "knowledge");
    }

    private String callModelChain(Prompt prompt, boolean useTools, String purpose) {
        RuntimeException last = null;
        for (int i = 0; i < chatModels.size(); i++) {
            String name = models.get(i);
            java.time.Instant cooling = modelCooldown.get(name);
            if (cooling != null && cooling.isAfter(java.time.Instant.now()) && i + 1 < chatModels.size()) {
                continue; // recently refused (quota / unknown model): go straight to the next model
            }
            long started = System.nanoTime();
            try {
                ChatClient.ChatClientRequestSpec spec =
                        ChatClient.builder(chatModels.get(i)).build().prompt(prompt);
                if (useTools && retrievalTools != null) {
                    spec = spec.tools(retrievalTools);
                }
                org.springframework.ai.chat.model.ChatResponse response = spec.call().chatResponse();
                String content = response == null || response.getResult() == null
                        ? null : response.getResult().getOutput().getText();
                if (usageMetrics != null) {
                    long in = 0;
                    long out = 0;
                    if (response != null && response.getMetadata() != null
                            && response.getMetadata().getUsage() != null) {
                        var usage = response.getMetadata().getUsage();
                        in = usage.getPromptTokens() == null ? 0 : usage.getPromptTokens();
                        out = usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens();
                    }
                    usageMetrics.recordSuccess(purpose, name,
                            java.time.Duration.ofNanos(System.nanoTime() - started), in, out);
                }
                activeModel = name;
                if (i > 0) {
                    log.info("Gemini answered with fallback model {}", name);
                }
                return content;
            } catch (RuntimeException ex) {
                last = ex;
                if (usageMetrics != null) {
                    usageMetrics.recordFailure(purpose, name, ex.getClass().getSimpleName());
                }
                if (ex instanceof org.springframework.ai.retry.NonTransientAiException) {
                    modelCooldown.put(name, java.time.Instant.now().plus(MODEL_COOLDOWN));
                }
                log.warn("Gemini model {} failed ({}){}", name, ex.getClass().getSimpleName(),
                        i + 1 < chatModels.size() ? "; trying " + models.get(i + 1) : "; no models left");
                log.info("Gemini model {} failure detail: {}", name, safeDetail(ex));
            }
        }
        throw last;
    }

    /**
     * Builds the prompt from the template files. The system instructions
     * and the user content are separate messages: the question and the
     * sources are template variables rendered into the user message only,
     * never concatenated into the instruction block.
     */
    private Prompt buildPrompt(String question, List<RetrievedChunk> context, String format) {
        SystemPromptTemplate systemTemplate =
                new SystemPromptTemplate(new ClassPathResource(SYSTEM_TEMPLATE));
        Message systemMessage = systemTemplate.createMessage(Map.of("format", format));
        PromptTemplate userTemplate =
                new PromptTemplate(new ClassPathResource(USER_TEMPLATE));
        Message userMessage = userTemplate.createMessage(Map.of(
                // personal data is redacted before it leaves the platform.
                "question", com.abc.icbtc.service.ai.PiiRedactor.redact(question == null ? "" : question),
                "sources", com.abc.icbtc.service.ai.PiiRedactor.redact(sourcesText(context))));
        return new Prompt(List.of(systemMessage, userMessage));
    }

    private String sourcesText(List<RetrievedChunk> context) {
        StringBuilder sources = new StringBuilder();
        for (RetrievedChunk chunk : context) {
            // Full chunk text (capped), not the 200-char citation preview.
            String excerpt = chunk.content();
            if (excerpt.length() > MAX_EXCERPT_CHARS) {
                excerpt = excerpt.substring(0, MAX_EXCERPT_CHARS).trim() + "…";
            }
            sources.append("[").append(chunk.documentTitle()).append("] ")
                    .append(excerpt).append("\n\n");
        }
        return sources.toString().trim();
    }

    /** A generated answer plus the model's confidence, when it parsed. */
    public record StructuredResult(String answer, Double confidence) {
    }
}
