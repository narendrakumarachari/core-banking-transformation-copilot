package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.ReadinessAssessment;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.ReadinessAssessmentRepository;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Readiness Agent.
 *
 * <p>Deterministic and fully explainable: a 0–100 readiness score per
 * application from five weighted dimensions (weights in parentheses):
 *
 * <ul>
 *   <li>Code analysability (25%): (10 − legacy complexity) / 10 × 100 —
 *       simpler code is easier to modernize. Applications without code
 *       samples use the inventory-derived complexity estimate.</li>
 *   <li>Risk, inverted (25%): 100 − risk score from the Risk Assessment
 *       Agent's formula (computed in memory, not persisted here).</li>
 *   <li>Data-migration readiness (20%): the percentage of the
 *       application's migration mappings that are APPROVED. 50 when no
 *       mappings exist yet (unknown, not zero).</li>
 *   <li>Test readiness (15%): the percentage of the application's test
 *       cases that are APPROVED. 50 when no test cases exist yet.</li>
 *   <li>Recommendation decided (15%): the percentage of the
 *       application's recommendations that have been decided (APPROVED or
 *       REJECTED). 0 when none exist — an undecided recommendation is a
 *       blocker, not an unknown.</li>
 * </ul>
 * A run targets one application, or all applications when no name is
 * given. Assessments are read-only facts: there is no approve/reject.
 */
@Service
public class ReadinessAgent implements Agent {

    public static final String AGENT_ID = "readiness";

    private static final double CODE_WEIGHT = 0.25;
    private static final double RISK_WEIGHT = 0.25;
    private static final double MIGRATION_WEIGHT = 0.20;
    private static final double TEST_WEIGHT = 0.15;
    private static final double RECOMMENDATION_WEIGHT = 0.15;

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final RiskAssessmentAgent riskAgent;
    private final ApplicationInventoryService inventoryService;
    private final MigrationMappingRepository mappings;
    private final TestCaseRepository testCases;
    private final RecommendationRepository recommendations;
    private final ReadinessAssessmentRepository assessments;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public ReadinessAgent(LegacyCodeAnalysisAgent analysisAgent,
                          RiskAssessmentAgent riskAgent,
                          ApplicationInventoryService inventoryService,
                          MigrationMappingRepository mappings,
                          TestCaseRepository testCases,
                          RecommendationRepository recommendations,
                          ReadinessAssessmentRepository assessments,
                          AgentRunService runService,
                          ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.riskAgent = riskAgent;
        this.inventoryService = inventoryService;
        this.mappings = mappings;
        this.testCases = testCases;
        this.recommendations = recommendations;
        this.assessments = assessments;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Readiness Agent";
    }

    /**
     * Executes the agent. A blank or null application name assesses ALL
     * applications (one assessment each); otherwise one application.
     */
    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        if (applicationName == null || applicationName.isBlank()) {
            AgentRun run = runService.start(AGENT_ID, "ALL_APPLICATIONS", null,
                    "All applications", requestedBy);
            List<Map<String, Object>> assessed = new ArrayList<>();
            for (ApplicationSummary app : inventoryService.listApplications()) {
                ReadinessAssessment assessment = assess(app, requestedBy);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("assessmentId", assessment.getId());
                entry.put("applicationName", assessment.getApplicationName());
                entry.put("score", assessment.getScore());
                assessed.add(entry);
            }
            Map<String, Object> findings = new LinkedHashMap<>();
            findings.put("assessments", assessed);
            findings.put("assessmentCount", assessed.size());
            String summary = "Assessed readiness for " + assessed.size() + " applications";
            return runService.complete(run, summary, toJson(findings));
        }
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        ReadinessAssessment assessment = assess(app, requestedBy);
        Map<String, Object> findings = new LinkedHashMap<>();
        List<Map<String, Object>> assessed = new ArrayList<>();
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("assessmentId", assessment.getId());
        entry.put("applicationName", assessment.getApplicationName());
        entry.put("score", assessment.getScore());
        assessed.add(entry);
        findings.put("assessments", assessed);
        findings.put("assessmentCount", 1);
        String summary = "Readiness for " + app.name() + ": " + assessment.getScore() + "/100";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Scores and persists a readiness assessment for one application. */
    public ReadinessAssessment assess(ApplicationSummary app, String assessedBy) {
        AnalysisResult analysis = analysisAgent.analyze(app);
        int codeAnalysability = (10 - analysis.complexityScore()) * 10;
        int riskInverted = 100 - riskAgent.computeScore(app).score();
        int migrationReadiness = percentApproved(
                mappings.countByApplicationName(app.name()),
                mappings.countByApplicationNameAndStatus(app.name(), MigrationMapping.MappingStatus.APPROVED),
                50);
        int testReadiness = percentApproved(
                testCases.countByApplicationName(app.name()),
                testCases.countByApplicationNameAndStatus(app.name(), TestCase.TestCaseStatus.APPROVED),
                50);
        int recommendationDecided = percentApproved(
                recommendations.countByApplicationName(app.name()),
                recommendations.countByApplicationNameAndStatus(app.name(), Recommendation.RecommendationStatus.APPROVED)
                        + recommendations.countByApplicationNameAndStatus(
                                app.name(), Recommendation.RecommendationStatus.REJECTED),
                0);

        double weighted = codeAnalysability * CODE_WEIGHT
                + riskInverted * RISK_WEIGHT
                + migrationReadiness * MIGRATION_WEIGHT
                + testReadiness * TEST_WEIGHT
                + recommendationDecided * RECOMMENDATION_WEIGHT;
        int score = (int) Math.round(weighted);

        Map<String, Object> dimensions = new LinkedHashMap<>();
        dimensions.put("codeAnalysability", codeAnalysability);
        dimensions.put("riskInverted", riskInverted);
        dimensions.put("dataMigration", migrationReadiness);
        dimensions.put("testReadiness", testReadiness);
        dimensions.put("recommendationDecided", recommendationDecided);
        Map<String, Object> weights = new LinkedHashMap<>();
        weights.put("codeAnalysability", CODE_WEIGHT);
        weights.put("riskInverted", RISK_WEIGHT);
        weights.put("dataMigration", MIGRATION_WEIGHT);
        weights.put("testReadiness", TEST_WEIGHT);
        weights.put("recommendationDecided", RECOMMENDATION_WEIGHT);
        dimensions.put("weights", weights);

        return assessments.save(new ReadinessAssessment(app.name(), score, toJson(dimensions), assessedBy));
    }

    /** Approved share as a percentage, or the fallback when nothing exists yet. */
    private int percentApproved(long total, long approved, int fallback) {
        if (total == 0) {
            return fallback;
        }
        return (int) Math.round(100.0 * approved / total);
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise readiness findings", ex);
        }
    }
}
