package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.BusinessAnalysis;
import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.repository.BusinessAnalysisRepository;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.service.RetrievalService;
import com.abc.icbtc.service.llm.RetrievedChunk;
import com.abc.icbtc.service.llm.Tokenizer;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Business Analysis Agent — the ninth and last agent of the nine-agent architecture: Business Analysis, Legacy Code Analysis,
 * Knowledge Discovery (covered by Knowledge Assistant),
 * Modernization Recommendation, Data Migration, API Modernization,
 * Testing Optimization, Risk Assessment and Transformation Readiness.
 *
 * <p>Deterministic and fully explainable: it explains one application's
 * business workflow for one topic using only the seeded ABC Bank knowledge
 * documents — no LLM call is involved, so the same documents always
 * produce the same analysis.
 *
 * <h2>Method (documented, in order)</h2>
 * <ol>
 *   <li>Retrieve the most relevant knowledge chunks for
 *       "{application} {topic}" with the {@link RetrievalService}
 *       (same scoring: 0.7 × cosine + 0.3 × keyword overlap, top 4), then
 *       supplement for recall: the retrieval scores keyword overlap on
 *       <em>exact</em> tokens, so a chunk that only says "loans" scores
 *       ~0 for topic "loan" even though it is clearly on topic. Any
 *       further chunk sharing a prefix-matched topic token is added too
 *       (at most 6 grounded chunks in total), most-shared tokens first,
 *       with its score being the share of topic tokens it matches.</li>
 *   <li><b>Grounding:</b> a chunk only counts if its full text shares at
 *       least one content token with the topic (prefix-matched, so
 *       "loans" matches topic token "loan"). This makes the no-coverage
 *       outcome deterministic: a topic no document mentions can never be
 *       "answered" from hash-embedding noise.</li>
 *   <li>Split each grounded chunk into sentences and classify each
 *       sentence into exactly one bucket, in this order:
 *       <ul>
 *         <li><b>Lifecycle state</b> — the sentence names a state of the
 *             account, application or process (dormant, active, closed,
 *             frozen, flagged, approved, declined, overdue, missed,
 *             reactivated, ...).</li>
 *         <li><b>Business rule</b> — the sentence contains a number
 *             together with a rule word (interest, rate, fee, limit,
 *             threshold, penalty, charge, minimum, maximum, percent) or
 *             a unit (dollars, months, days, years, times). Values are
 *             quoted verbatim from the sentence.</li>
 *         <li><b>Workflow step</b> — any other sentence that shares a
 *             topic token.</li>
 *       </ul>
 *       A sentence is only used if it shares a topic token, so the
 *       analysis stays on the requested topic.</li>
 *   <li>Every extracted statement is labelled DOCUMENTED and cited to its
 *       chunk and document. Each empty bucket produces one gap, labelled
 *       ASSUMED, stating plainly that the documents do not cover it —
 *       the agent never invents a fact to fill a gap.</li>
 *   <li><b>Confidence</b> = average retrieval score of the grounded
 *       chunks × (non-empty buckets / 3), rounded to two decimals and
 *       capped at 0.95. No grounded chunk means confidence 0.0 and an
 *       honest "no documented workflow found" result.</li>
 * </ol>
 *
 * <p>Analyses are informational: there is no approve/reject workflow,
 * like legacy code analyses. Human approval applies to the actions an
 * analysis recommends, not to the explanation itself.
 */
@Service
public class BusinessAnalysisAgent implements Agent {

    public static final String AGENT_ID = "business-analysis";

    private static final int MAX_STEPS = 8;
    private static final int MAX_RULES = 8;
    private static final int MAX_LIFECYCLE_STATES = 6;
    private static final int MAX_GROUNDED_CHUNKS = 6;
    private static final int EXCERPT_CHARS = 200;
    private static final double MAX_CONFIDENCE = 0.95;

    /** Sentence splitter: a sentence ends at. ! or ? followed by whitespace. */
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?])\\s+");

    /** A lifecycle state phrase, matched as a whole word/phrase (case-insensitive). */
    private static final Pattern LIFECYCLE_WORDS = Pattern.compile(
            "(?i)\\b(dormant|active|closed|frozen|flagged|approved|declined|suspended"
                    + "|overdue|missed|reactivated|blocked|expired|matured|defaulted"
                    + "|delinquent|on hold|under review|in progress)\\b");

    /** Words that mark a sentence as a numeric business rule when a number is present. */
    private static final Pattern RULE_WORDS = Pattern.compile(
            "(?i)\\b(interest|rate|fee|limit|threshold|penalty|charge|minimum|maximum"
                    + "|percent|dollars?|months?|days?|years?|times)\\b");

    private static final Pattern DIGIT = Pattern.compile("\\d");

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final RetrievalService retrievalService;
    private final KnowledgeChunkRepository chunks;
    private final BusinessAnalysisRepository analyses;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public BusinessAnalysisAgent(LegacyCodeAnalysisAgent analysisAgent,
                                 RetrievalService retrievalService,
                                 KnowledgeChunkRepository chunks,
                                 BusinessAnalysisRepository analyses,
                                 AgentRunService runService,
                                 ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.retrievalService = retrievalService;
        this.chunks = chunks;
        this.analyses = analyses;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Business Analysis Agent";
    }

    /**
     * Runs an overview analysis: the topic is the application name itself,
     * so the result covers the application's documented workflows in
     * general. The HTTP endpoint always passes an explicit topic.
     */
    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        return execute(applicationName, applicationName, requestedBy);
    }

    /** Runs the analysis for one application and topic and persists it. */
    public AgentRun execute(String applicationName, String topic, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        BusinessAnalysis analysis = analyze(app, topic.trim(), requestedBy);
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("analysisId", analysis.getId());
        findings.put("topic", analysis.getTopic());
        findings.put("stepCount", count(analysis.getWorkflowStepsJson()));
        findings.put("ruleCount", count(analysis.getBusinessRulesJson()));
        findings.put("lifecycleCount", count(analysis.getLifecycleStatesJson()));
        findings.put("gapCount", count(analysis.getGapsJson()));
        findings.put("confidence", analysis.getConfidence());
        findings.put("covered", analysis.getConfidence() > 0.0);
        String summary = analysis.getConfidence() > 0.0
                ? "Business analysis of " + app.name() + " — '" + analysis.getTopic() + "': "
                        + count(analysis.getWorkflowStepsJson()) + " step(s), "
                        + count(analysis.getBusinessRulesJson()) + " rule(s), "
                        + count(analysis.getLifecycleStatesJson())
                        + " lifecycle state(s), confidence " + analysis.getConfidence()
                : "No documented workflow found for '" + analysis.getTopic()
                        + "' in the ABC Bank knowledge base";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Analyses without persisting a run (used by tests and future callers). */
    public BusinessAnalysis analyze(ApplicationSummary app, String topic, String analysedBy) {
        Set<String> topicTokens = Tokenizer.tokenSet(topic);
        List<RetrievedChunk> retrieved =
                retrievalService.retrieve(app.name() + " " + topic);

        Map<Long, ChunkText> groundedById = new LinkedHashMap<>();
        for (RetrievedChunk chunk : retrieved) {
            chunks.findById(chunk.chunkId()).ifPresent(full -> {
                if (sharesTopicToken(full.getContent(), topicTokens)) {
                    groundedById.put(chunk.chunkId(), new ChunkText(chunk, full.getContent()));
                }
            });
        }
        // Recall supplement (see class Javadoc, step 1): chunks the exact-
        // token retrieval missed because they use a plural or variant form
        // of a topic token. Most-shared topic tokens first, then chunk id.
        if (groundedById.size() < MAX_GROUNDED_CHUNKS && !topicTokens.isEmpty()) {
            List<ChunkText> candidates = new ArrayList<>();
            for (KnowledgeChunk chunk : chunks.findAll()) {
                if (groundedById.containsKey(chunk.getId())) {
                    continue;
                }
                Set<String> shared = sharedTopicTokens(chunk.getContent(), topicTokens);
                if (shared.isEmpty()) {
                    continue;
                }
                double score = Math.round((double) shared.size() / topicTokens.size() * 100.0)
                        / 100.0;
                String excerpt = chunk.getContent();
                if (excerpt.length() > EXCERPT_CHARS) {
                    excerpt = excerpt.substring(0, EXCERPT_CHARS).trim() + "…";
                }
                candidates.add(new ChunkText(new RetrievedChunk(chunk.getId(),
                        chunk.getDocument().getId(), chunk.getDocument().getTitle(),
                        chunk.getDocument().getSource(), excerpt, score),
                        chunk.getContent()));
            }
            candidates.sort((a, b) -> {
                int byScore = Double.compare(b.chunk().score(), a.chunk().score());
                return byScore != 0 ? byScore
                        : Long.compare(a.chunk().chunkId(), b.chunk().chunkId());
            });
            for (ChunkText candidate : candidates) {
                if (groundedById.size() >= MAX_GROUNDED_CHUNKS) {
                    break;
                }
                groundedById.put(candidate.chunk().chunkId(), candidate);
            }
        }
        List<ChunkText> grounded = new ArrayList<>(groundedById.values());

        List<Map<String, Object>> steps = new ArrayList<>();
        List<Map<String, Object>> lifecycle = new ArrayList<>();
        List<Map<String, Object>> rules = new ArrayList<>();
        List<Map<String, Object>> gaps = new ArrayList<>();
        Set<String> seenSentences = new LinkedHashSet<>();

        for (ChunkText groundedChunk : grounded) {
            for (String sentence : splitSentences(groundedChunk.text())) {
                String normalised = sentence.toLowerCase().replaceAll("\\s+", " ").trim();
                if (normalised.length() < 10 || !seenSentences.add(normalised)) {
                    continue;
                }
                if (!sharesTopicToken(sentence, topicTokens)) {
                    continue;
                }
                Map<String, Object> item = citedItem(sentence, groundedChunk.chunk());
                if (isLifecycle(sentence)) {
                    if (lifecycle.size() < MAX_LIFECYCLE_STATES) {
                        lifecycle.add(item);
                    }
                } else if (isRule(sentence)) {
                    if (rules.size() < MAX_RULES) {
                        rules.add(item);
                    }
                } else if (steps.size() < MAX_STEPS) {
                    steps.add(item);
                }
            }
        }

        double confidence;
        if (grounded.isEmpty()) {
            confidence = 0.0;
            gaps.add(gap("No ABC Bank document covers '" + topic + "' for "
                    + app.name() + " — no workflow, rule or lifecycle state could be documented."));
        } else {
            if (steps.isEmpty()) {
                gaps.add(gap("No workflow steps are documented for '" + topic
                        + "' in the retrieved ABC Bank sources."));
            }
            if (rules.isEmpty()) {
                gaps.add(gap("No numeric business rules (rates, limits, thresholds, fees) are "
                        + "documented for '" + topic + "' in the retrieved ABC Bank sources."));
            }
            if (lifecycle.isEmpty()) {
                gaps.add(gap("No lifecycle states are documented for '" + topic
                        + "' in the retrieved ABC Bank sources."));
            }
            double averageScore = grounded.stream()
                    .mapToDouble(c -> c.chunk().score()).average().orElse(0.0);
            int filledBuckets = (steps.isEmpty() ? 0 : 1) + (rules.isEmpty() ? 0 : 1)
                    + (lifecycle.isEmpty() ? 0 : 1);
            confidence = Math.min(MAX_CONFIDENCE,
                    Math.round(averageScore * filledBuckets / 3.0 * 100.0) / 100.0);
        }

        String summary = confidence > 0.0
                ? "Business analysis of " + app.name() + " — '" + topic + "': "
                        + steps.size() + " step(s), " + rules.size() + " rule(s), "
                        + lifecycle.size() + " lifecycle state(s)"
                : "No documented workflow found for '" + topic + "'";
        return analyses.save(new BusinessAnalysis(app.name(), topic, summary,
                toJsonList(steps), toJsonList(lifecycle), toJsonList(rules), toJsonList(gaps),
                confidence, analysedBy));
    }

    private Map<String, Object> citedItem(String text, RetrievedChunk chunk) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("text", text);
        item.put("label", "DOCUMENTED");
        item.put("chunkId", chunk.chunkId());
        item.put("documentId", chunk.documentId());
        item.put("documentTitle", chunk.documentTitle());
        item.put("source", chunk.source());
        return item;
    }

    private Map<String, Object> gap(String text) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("text", text);
        item.put("label", "ASSUMED");
        return item;
    }

    /** True when the sentence names a lifecycle state of an account, application or process. */
    private boolean isLifecycle(String sentence) {
        return LIFECYCLE_WORDS.matcher(sentence).find();
    }

    /** True when the sentence states a numeric business rule (value quoted verbatim). */
    private boolean isRule(String sentence) {
        return DIGIT.matcher(sentence).find() && RULE_WORDS.matcher(sentence).find();
    }

    /** Splits chunk text into sentences on. ! ? followed by whitespace. */
    private List<String> splitSentences(String text) {
        List<String> sentences = new ArrayList<>();
        for (String part : SENTENCE_SPLIT.split(text.replaceAll("\\s+", " ").trim())) {
            String sentence = part.trim();
            if (!sentence.isEmpty()) {
                sentences.add(sentence);
            }
        }
        return sentences;
    }

    /**
     * True when the text shares a content token with the topic. Tokens match
     * by prefix (minimum 4 characters), so "loans" matches topic token
     * "loan" and "payments" matches "payment".
     */
    private boolean sharesTopicToken(String text, Set<String> topicTokens) {
        if (topicTokens.isEmpty()) {
            return true;
        }
        return !sharedTopicTokens(text, topicTokens).isEmpty();
    }

    /** The topic tokens a text shares (prefix-matched, see {@link #sharesTopicToken}). */
    private Set<String> sharedTopicTokens(String text, Set<String> topicTokens) {
        Set<String> shared = new LinkedHashSet<>();
        for (String token : Tokenizer.tokenSet(text)) {
            for (String topicToken : topicTokens) {
                if (token.equals(topicToken)
                        || (token.length() >= 4 && topicToken.length() >= 4
                                && (token.startsWith(topicToken)
                                        || topicToken.startsWith(token)))) {
                    shared.add(topicToken);
                }
            }
        }
        return shared;
    }

    private int count(String json) {
        if (json == null || json.isBlank()) {
            return 0;
        }
        try {
            return objectMapper.readTree(json).size();
        } catch (Exception ex) {
            return 0;
        }
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise business analysis findings", ex);
        }
    }

    private String toJsonList(List<Map<String, Object>> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise business analysis items", ex);
        }
    }

    /** A retrieved chunk with its full (untruncated) text. */
    private record ChunkText(RetrievedChunk chunk, String text) {
    }
}
