package com.abc.icbtc.service.orchestration;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.OrchestrationRun;
import com.abc.icbtc.repository.OrchestrationRunRepository;
import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.service.KnowledgeAssistantService;
import com.abc.icbtc.service.agents.ApiModernizationAgent;
import com.abc.icbtc.service.agents.BusinessAnalysisAgent;
import com.abc.icbtc.service.agents.DataMigrationAgent;
import com.abc.icbtc.service.agents.LegacyCodeAnalysisAgent;
import com.abc.icbtc.service.agents.ModernizationRecommendationAgent;
import com.abc.icbtc.service.agents.ReadinessAgent;
import com.abc.icbtc.service.agents.RiskAssessmentAgent;
import com.abc.icbtc.service.agents.TestingAgent;
import com.abc.icbtc.service.events.EventPublisher;
import com.abc.icbtc.web.dto.AgentInvocationResult;
import com.abc.icbtc.web.dto.AskResponse;
import com.abc.icbtc.web.dto.OrchestrateResponse;
import com.abc.icbtc.web.dto.OrchestrationRunResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default orchestrator.
 *
 * <h2>Design — defined workflows, not autonomous agents</h2>
 * Routing is a deterministic keyword classification over the request
 * text ({@link #classify(String)}): no LLM call is made to decide which
 * agents run, so routing is fully explainable and reproducible, and the
 * same request always invokes the same agents. Each selected agent is
 * then invoked through its existing service — the orchestrator does not
 * re-implement any agent and never modifies agent code.
 *
 * <h2>Intent classification rules (in fixed priority order)</h2>
 * <ol>
 *   <li>risk / compliance / fraud → Risk Assessment Agent</li>
 *   <li>test / testing / test case → Testing Optimization Agent</li>
 *   <li>data migrat- / schema / field mapping → Data Migration Agent</li>
 *   <li>api / rest / endpoint → API Modernization Agent</li>
 *   <li>readiness / ready for / preparedness → Transformation Readiness Agent</li>
 *   <li>modernis- / moderniz- / recommend / strategy / refactor /
 *       replatform → Legacy Code Analysis + Modernization Recommendation</li>
 *   <li>explain / describe / "what is" / "how does" / workflow /
 *       "business rule" / overview → Business Analysis Agent, plus
 *       Knowledge Discovery (an explanation is grounded in the
 *       knowledge base)</li>
 *   <li>a question (ends with "?" or starts with what/how/why/when/which)
 *       → Knowledge Discovery (Knowledge Assistant, which retrieves via
 *       the existing RetrievalService)</li>
 * </ol>
 * Rules may combine: "Explain X and recommend how to modernise it"
 * invokes Business Analysis + Knowledge Discovery + Legacy Code Analysis
 * + Modernization Recommendation. A request matching no rule gets intent
 * GENERAL and is answered by Business Analysis (when an application is
 * known) plus Knowledge Discovery.
 *
 * <h2>Failure handling</h2>
 * Each agent invocation is retried once on a transient failure
 * (any RuntimeException other than NoSuchElementException, which means
 * "unknown application" and is deterministic, not transient). A failed
 * agent is recorded with status FAILED and its error message; the run
 * continues with the remaining agents. The run status is COMPLETED when
 * every planned agent succeeded, PARTIAL when at least one succeeded,
 * FAILED when none did.
 *
 * <h2>Permissions and safety</h2>
 * The endpoint requires authentication (SecurityConfig's authenticated
 * default); the orchestrator itself never approves anything and never
 * writes to the banking-domain tables — it only reads the inventory and
 * invokes agent services that persist their own runs.
 */
@Service
public class DefaultOrchestrator implements Orchestrator {

    /** The nine agents, in the order they are invoked and reported. */
    public static final String BUSINESS_ANALYSIS = "business-analysis";
    public static final String KNOWLEDGE_DISCOVERY = "knowledge-discovery";
    public static final String LEGACY_CODE_ANALYSIS = "legacy-code-analysis";
    public static final String MODERNIZATION_RECOMMENDATION = "modernization-recommendation";
    public static final String DATA_MIGRATION = "data-migration";
    public static final String API_MODERNIZATION = "api-modernization";
    public static final String TESTING = "testing";
    public static final String RISK_ASSESSMENT = "risk-assessment";
    public static final String READINESS = "readiness";

    private static final int SUMMARY_CHARS = 500;

    /** Classification result: the intent label and the agents to invoke. */
    public record Plan(String intent, List<String> agentIds) {
    }

    private final BusinessAnalysisAgent businessAnalysisAgent;
    private final LegacyCodeAnalysisAgent legacyCodeAnalysisAgent;
    private final ModernizationRecommendationAgent recommendationAgent;
    private final DataMigrationAgent dataMigrationAgent;
    private final ApiModernizationAgent apiModernizationAgent;
    private final TestingAgent testingAgent;
    private final RiskAssessmentAgent riskAssessmentAgent;
    private final ReadinessAgent readinessAgent;
    private final KnowledgeAssistantService knowledgeAssistantService;
    private final ApplicationInventoryService inventoryService;
    private final OrchestrationRunRepository runs;
    private final EventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public DefaultOrchestrator(BusinessAnalysisAgent businessAnalysisAgent,
                               LegacyCodeAnalysisAgent legacyCodeAnalysisAgent,
                               ModernizationRecommendationAgent recommendationAgent,
                               DataMigrationAgent dataMigrationAgent,
                               ApiModernizationAgent apiModernizationAgent,
                               TestingAgent testingAgent,
                               RiskAssessmentAgent riskAssessmentAgent,
                               ReadinessAgent readinessAgent,
                               KnowledgeAssistantService knowledgeAssistantService,
                               ApplicationInventoryService inventoryService,
                               OrchestrationRunRepository runs,
                               EventPublisher eventPublisher,
                               ObjectMapper objectMapper) {
        this.businessAnalysisAgent = businessAnalysisAgent;
        this.legacyCodeAnalysisAgent = legacyCodeAnalysisAgent;
        this.recommendationAgent = recommendationAgent;
        this.dataMigrationAgent = dataMigrationAgent;
        this.apiModernizationAgent = apiModernizationAgent;
        this.testingAgent = testingAgent;
        this.riskAssessmentAgent = riskAssessmentAgent;
        this.readinessAgent = readinessAgent;
        this.knowledgeAssistantService = knowledgeAssistantService;
        this.inventoryService = inventoryService;
        this.runs = runs;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    /**
     * Deterministic intent classification over the request text.
     * Pure function of the text — no LLM, no state — so routing is
     * explainable and unit-testable.
     */
    private com.abc.icbtc.service.ai.AiReasoner reasoner;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReasoner(com.abc.icbtc.service.ai.AiReasoner reasoner) {
        this.reasoner = reasoner;
    }

    /** LLM routing result (prompts/intent-routing-*.st). */
    public record LlmRoute(String intent, String reasoning) {
    }

    private static final java.util.Map<String, List<String>> INTENT_AGENTS = java.util.Map.of(
            BUSINESS_ANALYSIS, List.of(BUSINESS_ANALYSIS),
            KNOWLEDGE_DISCOVERY, List.of(KNOWLEDGE_DISCOVERY),
            LEGACY_CODE_ANALYSIS, List.of(LEGACY_CODE_ANALYSIS),
            MODERNIZATION_RECOMMENDATION, List.of(LEGACY_CODE_ANALYSIS, MODERNIZATION_RECOMMENDATION),
            DATA_MIGRATION, List.of(DATA_MIGRATION),
            API_MODERNIZATION, List.of(API_MODERNIZATION),
            TESTING, List.of(TESTING),
            RISK_ASSESSMENT, List.of(RISK_ASSESSMENT),
            READINESS, List.of(READINESS));

    /**
     * routing uses the LLM when one is configured (the model picks one
     * of the nine allowed intents and explains why; anything else is
     * rejected), and falls back to the deterministic keyword rules otherwise.
     */
    Plan route(String requestText) {
        if (reasoner != null && reasoner.aiAvailable()) {
            var ai = reasoner.reason("intent-routing", "v1",
                    java.util.Map.of("request", requestText == null ? "" : requestText), LlmRoute.class);
            if (ai.isPresent() && ai.get().value().intent() != null) {
                String intent = ai.get().value().intent().trim().toLowerCase(java.util.Locale.ROOT);
                List<String> agents = INTENT_AGENTS.get(intent);
                if (agents != null) {
                    String label = intent.toUpperCase(java.util.Locale.ROOT).replace('-', '_')
                            + " (AI-routed: " + ai.get().value().reasoning() + ")";
                    // orchestration_runs.intent is VARCHAR(80).
                    return new Plan(label.length() > 80 ? label.substring(0, 77) + "..." : label, agents);
                }
            }
        }
        return classify(requestText);
    }

    public static Plan classify(String requestText) {
        String text = requestText == null ? "" : requestText.toLowerCase();
        List<String> agents = new ArrayList<>();
        List<String> intentParts = new ArrayList<>();

        if (containsAny(text, "risk", "compliance", "fraud")) {
            agents.add(RISK_ASSESSMENT);
            intentParts.add("RISK");
        }
        if (containsAny(text, "test", "testing")) {
            agents.add(TESTING);
            intentParts.add("TESTING");
        }
        if (containsAny(text, "data migrat", "migrat data", "schema", "field mapping",
                "data mapping")) {
            agents.add(DATA_MIGRATION);
            intentParts.add("DATA_MIGRATION");
        }
        if (containsAny(text, "api", "rest", "endpoint")) {
            agents.add(API_MODERNIZATION);
            intentParts.add("API_MODERNISATION");
        }
        if (containsAny(text, "readiness", "ready for", "preparedness")) {
            agents.add(READINESS);
            intentParts.add("READINESS");
        }
        if (containsAny(text, "modernis", "moderniz", "recommend", "strategy",
                "refactor", "replatform")) {
            agents.add(LEGACY_CODE_ANALYSIS);
            agents.add(MODERNIZATION_RECOMMENDATION);
            intentParts.add("MODERNISE");
        }
        if (containsAny(text, "explain", "describe", "what is", "how does", "workflow",
                "business rule", "overview", "tell me about")) {
            agents.add(BUSINESS_ANALYSIS);
            // An explanation is grounded in the knowledge base.
            agents.add(KNOWLEDGE_DISCOVERY);
            intentParts.add("EXPLAIN");
        }
        if (isQuestion(text)) {
            agents.add(KNOWLEDGE_DISCOVERY);
            intentParts.add("ASK");
        }
        if (agents.isEmpty()) {
            return new Plan("GENERAL", List.of(BUSINESS_ANALYSIS, KNOWLEDGE_DISCOVERY));
        }
        // Report agents in the canonical nine-agent order, not rule order.
        List<String> ordered = List.of(BUSINESS_ANALYSIS, KNOWLEDGE_DISCOVERY,
                LEGACY_CODE_ANALYSIS, MODERNIZATION_RECOMMENDATION, DATA_MIGRATION,
                API_MODERNIZATION, TESTING, RISK_ASSESSMENT, READINESS).stream()
                .filter(agents::contains)
                .toList();
        String intent = intentParts.size() == 1 ? intentParts.get(0)
                : String.join("_AND_", orderedIntentParts(intentParts));
        return new Plan(intent, ordered);
    }

    private static List<String> orderedIntentParts(List<String> parts) {
        List<String> order = List.of("EXPLAIN", "ASK", "MODERNISE", "DATA_MIGRATION",
                "API_MODERNISATION", "TESTING", "RISK", "READINESS");
        return order.stream().filter(parts::contains).toList();
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isQuestion(String text) {
        String trimmed = text.trim();
        return trimmed.endsWith("?")
                || trimmed.startsWith("what ") || trimmed.startsWith("how ")
                || trimmed.startsWith("why ") || trimmed.startsWith("when ")
                || trimmed.startsWith("which ") || trimmed.startsWith("who ");
    }

    @Override
    @Transactional
    public OrchestrateResponse orchestrate(String request, String applicationName,
                                           String topic, String requestedBy) {
        String traceId = UUID.randomUUID().toString();
        Plan plan = route(request);
        String appName = resolveApplicationName(applicationName, request);
        String effectiveTopic = (topic != null && !topic.isBlank()) ? topic.trim()
                : (appName != null ? appName : request);

        List<AgentInvocationResult> invoked = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        List<String> summaryParts = new ArrayList<>();
        int knowledgeCitations = -1;

        for (String agentId : plan.agentIds()) {
            AgentInvocationResult result = invokeWithRetry(agentId, request, appName,
                    effectiveTopic, requestedBy, errors);
            invoked.add(result);
            if ("COMPLETED".equals(result.status())) {
                summaryParts.add(displayName(agentId) + ": " + result.summary());
            }
            if (KNOWLEDGE_DISCOVERY.equals(agentId) && "COMPLETED".equals(result.status())) {
                knowledgeCitations = lastKnowledgeCitations;
            }
            publishAgentRunCompleted(traceId, result);
        }
        if (knowledgeCitations >= 0) {
            eventPublisher.publish(EventPublisher.KNOWLEDGE_ASKED, toJson(Map.of(
                    "traceId", traceId,
                    "question", request,
                    "citations", knowledgeCitations,
                    "requestedBy", requestedBy)));
        }

        long succeeded = invoked.stream().filter(r -> "COMPLETED".equals(r.status())).count();
        OrchestrationRun.OrchestrationStatus status = succeeded == invoked.size()
                ? OrchestrationRun.OrchestrationStatus.COMPLETED
                : succeeded > 0
                        ? OrchestrationRun.OrchestrationStatus.PARTIAL
                        : OrchestrationRun.OrchestrationStatus.FAILED;
        String combinedSummary = summaryParts.isEmpty()
                ? "No agent completed successfully for this request. Errors: "
                        + String.join("; ", errors)
                : String.join(" ", summaryParts);

        OrchestrationRun run = new OrchestrationRun(request, plan.intent(), appName,
                traceId, requestedBy);
        run.setAgentsInvokedJson(toJson(invoked));
        run.setErrorsJson(toJson(errors));
        run.setCombinedSummary(combinedSummary);
        run.setStatus(status);
        run.setCompletedAt(Instant.now());
        run = runs.save(run);

        return new OrchestrateResponse(run.getId(), plan.intent(), invoked, combinedSummary,
                traceId, errors, requestedBy, run.getRequestedAt());
    }

    /** Citations returned by the most recent knowledge-discovery invocation. */
    private int lastKnowledgeCitations;

    private AgentInvocationResult invokeWithRetry(String agentId, String request,
                                                  String appName, String topic,
                                                  String requestedBy, List<String> errors) {
        String targetName = appName != null ? appName : "knowledge-base";
        try {
            return invoke(agentId, request, appName, topic, requestedBy, targetName);
        } catch (NoSuchElementException ex) {
            // Unknown application: deterministic, not transient — no retry.
            String message = displayName(agentId) + " failed: " + ex.getMessage();
            errors.add(message);
            return new AgentInvocationResult(agentId, targetName, "FAILED", message);
        } catch (RuntimeException ex) {
            // One retry on a transient agent failure, then record the failure.
            try {
                return invoke(agentId, request, appName, topic, requestedBy, targetName);
            } catch (RuntimeException retryEx) {
                String message = displayName(agentId) + " failed after retry: "
                        + retryEx.getMessage();
                errors.add(message);
                return new AgentInvocationResult(agentId, targetName, "FAILED", message);
            }
        }
    }

    private AgentInvocationResult invoke(String agentId, String request, String appName,
                                         String topic, String requestedBy, String targetName) {
        switch (agentId) {
            case BUSINESS_ANALYSIS -> {
                requireApp(agentId, appName);
                AgentRun run = businessAnalysisAgent.execute(appName, topic, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case KNOWLEDGE_DISCOVERY -> {
                AskResponse answer = knowledgeAssistantService.ask(request);
                lastKnowledgeCitations = answer.citations().size();
                return completed(agentId, targetName, truncate(answer.answer()));
            }
            case LEGACY_CODE_ANALYSIS -> {
                requireApp(agentId, appName);
                AgentRun run = legacyCodeAnalysisAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case MODERNIZATION_RECOMMENDATION -> {
                requireApp(agentId, appName);
                AgentRun run = recommendationAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case DATA_MIGRATION -> {
                requireApp(agentId, appName);
                AgentRun run = dataMigrationAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case API_MODERNIZATION -> {
                requireApp(agentId, appName);
                AgentRun run = apiModernizationAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case TESTING -> {
                requireApp(agentId, appName);
                AgentRun run = testingAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case RISK_ASSESSMENT -> {
                requireApp(agentId, appName);
                AgentRun run = riskAssessmentAgent.execute(appName, requestedBy);
                return completed(agentId, appName, run.getSummary());
            }
            case READINESS -> {
                AgentRun run = readinessAgent.execute(appName, requestedBy);
                return completed(agentId, appName != null ? appName : "All applications",
                        run.getSummary());
            }
            default -> throw new IllegalArgumentException("Unknown agent: " + agentId);
        }
    }

    private void requireApp(String agentId, String appName) {
        if (appName == null) {
            throw new NoSuchElementException(
                    "No application identified in the request — " + displayName(agentId)
                    + " needs an applicationName");
        }
    }

    private AgentInvocationResult completed(String agentId, String targetName, String summary) {
        return new AgentInvocationResult(agentId, targetName, "COMPLETED", truncate(summary));
    }

    private String displayName(String agentId) {
        return switch (agentId) {
            case BUSINESS_ANALYSIS -> "Business Analysis Agent";
            case KNOWLEDGE_DISCOVERY -> "Knowledge Discovery Agent";
            case LEGACY_CODE_ANALYSIS -> "Legacy Code Analysis Agent";
            case MODERNIZATION_RECOMMENDATION -> "Modernization Recommendation Agent";
            case DATA_MIGRATION -> "Data Migration Agent";
            case API_MODERNIZATION -> "API Modernization Agent";
            case TESTING -> "Testing Optimization Agent";
            case RISK_ASSESSMENT -> "Risk Assessment Agent";
            case READINESS -> "Transformation Readiness Agent";
            default -> agentId;
        };
    }

    /**
     * The application for the request: the explicit name when given,
     * otherwise the first inventory application whose name appears in
     * the request text, otherwise null (agents that need an application
     * then fail with a recorded error instead of guessing).
     */
    private String resolveApplicationName(String applicationName, String request) {
        if (applicationName != null && !applicationName.isBlank()) {
            return applicationName.trim();
        }
        String lower = request == null ? "" : request.toLowerCase();
        return inventoryService.listApplications().stream()
                .filter(app -> lower.contains(app.name().toLowerCase()))
                .map(app -> app.name())
                .findFirst()
                .orElse(null);
    }

    private void publishAgentRunCompleted(String traceId, AgentInvocationResult result) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("traceId", traceId);
        payload.put("agentType", result.agentType());
        payload.put("targetName", result.targetName());
        payload.put("status", result.status());
        payload.put("summary", result.summary());
        eventPublisher.publish(EventPublisher.AGENT_RUN_COMPLETED, toJson(payload));
    }

    private String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= SUMMARY_CHARS ? text : text.substring(0, SUMMARY_CHARS) + "…";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise orchestration data", ex);
        }
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.nullNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.nullNode();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrchestrationRunResponse> listRuns(Pageable pageable) {
        return runs.findAll(pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public OrchestrationRunResponse getRun(Long id) {
        OrchestrationRun run = runs.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Orchestration run not found: " + id));
        return toResponse(run);
    }

    private OrchestrationRunResponse toResponse(OrchestrationRun run) {
        return new OrchestrationRunResponse(run.getId(), run.getRequest(), run.getIntent(),
                run.getApplicationName(), parseJson(run.getAgentsInvokedJson()),
                parseJson(run.getErrorsJson()), run.getCombinedSummary(),
                run.getStatus().name(), run.getTraceId(), run.getRequestedBy(),
                run.getRequestedAt(), run.getCompletedAt());
    }
}
