package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Modernization Recommendation Agent.
 *
 * <p>Deterministic rules over the inventory entry plus a fresh legacy
 * analysis. The rules are evaluated in order; the first matching rule
 * wins. Rationale and evidence always name the findings the decision
 * relied on, so a human reviewer can check the recommendation.
 *
 * <h2>Rules (in order)</h2>
 * <ol>
 *   <li>RETIRE: NOT_STARTED, no code samples, no
 *       dependencies and LOW risk → RETIRE (effort S, confidence 0.65):
 *       nothing exists that is worth keeping, nothing is worth
 *       replacing, and work has not started — the capability can simply
 *       be switched off. No application in the current inventory matches
 *       (the only sample-less application, Internet Banking, is MEDIUM
 *       risk), so the rule is reachable for future inventory entries and
 *       is covered by a unit-style test with a constructed summary.</li>
 *   <li>REPLACE: NOT_STARTED, no code samples, no
 *       dependencies and MEDIUM risk → REPLACE (M, 0.68): the capability
 *       is still needed, but there is no reusable code to modernize, so
 *       buying or building a modern replacement is cheaper than
 *       rebuilding from inventory data alone. Fires live for Internet
 *       Banking. (A LOW-risk application takes the RETIRE rule above
 *       instead; a HIGH-risk one falls through to the REFACTOR rules,
 *       because retiring or replacing a high-risk capability without any
 *       code to inspect is not a decision an agent should make alone.)</li>
 *   <li>Complexity 8+ → RE_ARCHITECT (effort L, confidence 0.85): the
 *       codebase is too tangled to refactor safely in place.</li>
 *   <li>COBOL present and complexity 6+ → RE_ARCHITECT (L, 0.80): legacy
 *       language plus high complexity.</li>
 *   <li>SOAP endpoint present and risk HIGH → RE_ARCHITECT (L, 0.78): the
 *       integration surface itself must be rebuilt.</li>
 *   <li>Batch job present and risk LOW → REPLATFORM (M, 0.72): the batch
 *       workload moves as-is to a managed runtime.</li>
 *   <li>Risk LOW and complexity 4 or less, no COBOL → REHOST (S, 0.70):
 *       lift-and-shift is enough.</li>
 *   <li>Risk HIGH → REFACTOR (M, 0.75): restructure the code in place.</li>
 *   <li>Otherwise → REFACTOR (M, 0.70).</li>
 * </ol>
 * Confidence is reduced by 0.05 when no code samples exist (the analysis
 * then rests on inventory data only), floored at 0.50. The recommendation
 * is UNVERIFIED until a human approves or rejects it.
 */
@Service
public class ModernizationRecommendationAgent implements Agent {

    public static final String AGENT_ID = "modernization-recommendation";

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final RecommendationRepository recommendations;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public ModernizationRecommendationAgent(LegacyCodeAnalysisAgent analysisAgent,
                                            RecommendationRepository recommendations,
                                            AgentRunService runService,
                                            ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.recommendations = recommendations;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Modernization Recommendation Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        Recommendation recommendation = recommend(app);
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("recommendationId", recommendation.getId());
        findings.put("strategy", recommendation.getStrategy());
        findings.put("effort", recommendation.getEffort());
        findings.put("confidence", recommendation.getConfidence());
        findings.put("agreesWithCurrentStrategy",
                recommendation.getStrategy().equals(app.modernizationStrategy()));
        findings.put("currentStrategy", app.modernizationStrategy());
        String summary = "Recommended " + recommendation.getStrategy() + " for " + app.name()
                + " (effort " + recommendation.getEffort()
                + ", confidence " + recommendation.getConfidence() + ")";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Resolves an application name (case-insensitive) or fails with 404. */
    public ApplicationSummary resolve(String applicationName) {
        return analysisAgent.resolve(applicationName);
    }

    /** Computes and persists a recommendation for the application. */
    public Recommendation recommend(ApplicationSummary app) {
        AnalysisResult analysis = analysisAgent.analyze(app);
        String strategy;
        String effort;
        double confidence;
        String rule;

        boolean noReusableCode = !analysis.hasSamples() && analysis.dependencies().isEmpty();
        if ("NOT_STARTED".equals(app.status()) && noReusableCode && "LOW".equals(app.riskLevel())) {
            strategy = "RETIRE";
            effort = "S";
            confidence = 0.65;
            rule = "Work has not started, there are no code samples and no dependencies — "
                    + "nothing exists that is worth keeping or replacing.";
        } else if ("NOT_STARTED".equals(app.status()) && noReusableCode
                && "MEDIUM".equals(app.riskLevel())) {
            strategy = "REPLACE";
            effort = "M";
            confidence = 0.68;
            rule = "Work has not started and there is no reusable code (no samples, no "
                    + "dependencies), so replacing the capability with a modern product is "
                    + "cheaper than rebuilding it from inventory data alone.";
        } else if (analysis.complexityScore() >= 8) {
            strategy = "RE_ARCHITECT";
            effort = "L";
            confidence = 0.85;
            rule = "Complexity " + analysis.complexityScore() + "/10 is too high to refactor safely in place.";
        } else if (analysis.languages().contains("COBOL") && analysis.complexityScore() >= 6) {
            strategy = "RE_ARCHITECT";
            effort = "L";
            confidence = 0.80;
            rule = "COBOL codebase with complexity " + analysis.complexityScore()
                    + "/10 — the language and the tangled code must go together.";
        } else if (analysis.patterns().contains("soap-endpoint") && "HIGH".equals(app.riskLevel())) {
            strategy = "RE_ARCHITECT";
            effort = "L";
            confidence = 0.78;
            rule = "High-risk application whose integration surface is a legacy SOAP endpoint.";
        } else if (analysis.patterns().contains("batch-job") && "LOW".equals(app.riskLevel())) {
            strategy = "REPLATFORM";
            effort = "M";
            confidence = 0.72;
            rule = "Low-risk batch workload — move it as-is to a managed runtime.";
        } else if ("LOW".equals(app.riskLevel()) && analysis.complexityScore() <= 4
                && !analysis.languages().contains("COBOL")) {
            strategy = "REHOST";
            effort = "S";
            confidence = 0.70;
            rule = "Low risk and low complexity (" + analysis.complexityScore()
                    + "/10) — lift-and-shift is enough.";
        } else if ("HIGH".equals(app.riskLevel())) {
            strategy = "REFACTOR";
            effort = "M";
            confidence = 0.75;
            rule = "High risk but tractable code — restructure in place with tests.";
        } else {
            strategy = "REFACTOR";
            effort = "M";
            confidence = 0.70;
            rule = "Medium risk, moderate complexity — restructure in place.";
        }

        if (!analysis.hasSamples()) {
            confidence = Math.max(0.50, confidence - 0.05);
            rule += " No code samples were available, so this rests on inventory data only.";
        }

        String rationale = rule + " Current strategy is " + app.modernizationStrategy()
                + "; this recommendation " + (strategy.equals(app.modernizationStrategy())
                ? "agrees with it." : "differs from it.")
                + " Risk level " + app.riskLevel() + ", complexity "
                + analysis.complexityScore() + "/10 (" + analysis.complexityExplanation() + ")."
                + (analysis.riskFlags().isEmpty() ? ""
                : " Risk flags: " + String.join("; ", analysis.riskFlags()) + ".");

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("languages", analysis.languages());
        evidence.put("totalLines", analysis.totalLines());
        evidence.put("patterns", analysis.patterns());
        evidence.put("businessRules", analysis.businessRules());
        evidence.put("dependencies", analysis.dependencies());
        evidence.put("complexityScore", analysis.complexityScore());
        evidence.put("riskFlags", analysis.riskFlags());
        evidence.put("hasSamples", analysis.hasSamples());
        evidence.put("currentStrategy", app.modernizationStrategy());
        evidence.put("riskLevel", app.riskLevel());
        evidence.put("status", app.status());

        Recommendation recommendation = new Recommendation(app.name(), AGENT_ID, strategy,
                rationale, toJson(evidence), effort, BigDecimal.valueOf(confidence));
        StrategyDetail detail = detailFor(strategy);
        recommendation.setBenefitsJson(toJsonStrings(detail.benefits()));
        recommendation.setRisksJson(toJsonStrings(detail.risks()));
        recommendation.setDependenciesJson(toJsonStrings(detail.dependencies()));
        return recommendations.save(recommendation);
    }

    /**
     * Benefits, risks and dependencies for each of the six reachable
     * strategies. RETAIN is listed for completeness — no
     * current rule emits it — so every strategy a reviewer may see has
     * its trade-offs spelled out.
     */
    static StrategyDetail detailFor(String strategy) {
        return switch (strategy) {
            case "RETIRE" -> new StrategyDetail(
                    List.of("No migration or build cost", "Removes a legacy maintenance burden",
                            "Frees the team for higher-value applications"),
                    List.of("The capability may still be needed by an undocumented consumer",
                            "Data retention or regulatory duties may survive the application"),
                    List.of("Confirmation that no downstream system calls this application",
                            "Data archival or deletion approval"));
            case "REPLACE" -> new StrategyDetail(
                    List.of("Modern off-the-shelf capability with vendor support",
                            "No legacy code to untangle", "Faster time to value than a rebuild"),
                    List.of("Vendor lock-in and licensing cost",
                            "Data migration from the legacy store is still required",
                            "Fit gaps may need customisation"),
                    List.of("An approved data-migration mapping for the legacy data",
                            "The replacement product's API plan"));
            case "RE_ARCHITECT" -> new StrategyDetail(
                    List.of("Removes the legacy constraints entirely",
                            "Cloud-native design with current security controls"),
                    List.of("Largest effort and longest timeline",
                            "Highest delivery risk of all strategies"),
                    List.of("Approved architecture and API plan",
                            "Data-migration mappings for every legacy field"));
            case "REPLATFORM" -> new StrategyDetail(
                    List.of("Low code change for a managed runtime",
                            "Keeps the proven business logic"),
                    List.of("Legacy constraints (e.g. batch windows) may survive the move",
                            "Runtime costs can grow with usage"),
                    List.of("A managed runtime that supports the current workload",
                            "Regression test suite for the batch output"));
            case "REHOST" -> new StrategyDetail(
                    List.of("Cheapest and fastest move", "No code change required"),
                    List.of("None of the legacy risks are fixed — only the hosting changes",
                            "Technical debt is carried forward unchanged"),
                    List.of("Target hosting that matches the current operating model"));
            case "RETAIN" -> new StrategyDetail(
                    List.of("Zero change cost", "No migration risk"),
                    List.of("Legacy risk and maintenance cost continue",
                            "The application may block dependent modernizations"),
                    List.of("Continued support for the current platform"));
            default -> new StrategyDetail( // REFACTOR
                    List.of("Keeps the working system while improving it in place",
                            "Incremental delivery with reversible steps"),
                    List.of("Legacy constraints may limit how far refactoring can go",
                            "Requires a strong regression suite before each step"),
                    List.of("Approved test cases covering the current behaviour",
                            "An approved data-migration mapping where data moves"));
        };
    }

    /** Benefits, risks and dependencies for one strategy. */
    record StrategyDetail(List<String> benefits, List<String> risks, List<String> dependencies) {
    }

    private String toJsonStrings(List<String> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise recommendation lists", ex);
        }
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise recommendation data", ex);
        }
    }
}
