package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.RiskAssessment;
import com.abc.icbtc.domain.RiskItem;
import com.abc.icbtc.repository.RiskAssessmentRepository;
import com.abc.icbtc.repository.RiskItemRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Risk Assessment Agent.
 *
 * <p>Deterministic and fully explainable: a 0–100 risk score built from
 * documented factors, each contributing a named number of points. The
 * score is capped at 100 and the level follows the score:
 * LOW &lt; 40, MEDIUM 40–69, HIGH &gt;= 70.
 *
 * <h2>Factors</h2>
 * <ul>
 *   <li>Inventory risk level: HIGH +30, MEDIUM +15, LOW +0.</li>
 *   <li>Legacy complexity: complexity score × 3 (0–30).</li>
 *   <li>COBOL present: +10 (scarce maintenance skills).</li>
 *   <li>SOAP endpoint present: +8 (legacy protocol).</li>
 *   <li>Hardcoded business rules: +5 each, capped at +15.</li>
 *   <li>No code samples: +10 (the assessment rests on inventory data only).</li>
 *   <li>Open critical defects: the dashboard reports 5 open critical
 *       defects across 42 applications, and they concentrate on high-risk
 *       applications — HIGH +5, MEDIUM +2, LOW +0.</li>
 * </ul>
 * Assessments are read-only facts: there is no approve/reject. A fresh
 * run supersedes older rows; history is kept for the audit trail.
 *
 * <p>every assessment also generates one
 * {@link com.abc.icbtc.domain.RiskItem} per scored factor, so each risk
 * is individually tracked, prioritised and mitigated. Severity is derived
 * from the factor's points and the application's risk level, and a score
 * of 85 or above always escalates the largest factor to CRITICAL.
 *
 * <h2>Per-risk records</h2>
 * <ul>
 *   <li>Category is mapped from the factor: SOAP endpoint → dependency;
 *       no code samples → data-quality; COBOL / legacy complexity →
 *       technology; hardcoded rules / open defects → operational;
 *       inventory risk level → operational.</li>
 *   <li>Severity from the factor's points: &gt;= 25 CRITICAL, 15–24 HIGH,
 *       5–14 MEDIUM, 1–4 LOW, 0 LOW. When the total score is &gt;= 85 and
 *       no factor reached CRITICAL on points alone, the largest factor is
 *       escalated to CRITICAL, so a very-high-risk application always has
 *       at least one CRITICAL item.</li>
 *   <li>Probability follows the assessment level: HIGH → HIGH,
 *       MEDIUM → MEDIUM, LOW → LOW.</li>
 *   <li>Owner follows the category: technology / dependency →
 *       SOLUTION_ARCHITECT, data-quality → DATA_ENGINEER,
 *       operational → PROJECT_MANAGER, regulatory → COMPLIANCE_OFFICER.</li>
 * </ul>
 */
@Service
public class RiskAssessmentAgent implements Agent {

    public static final String AGENT_ID = "risk-assessment";

    /** Open critical defects from the dashboard (5 of 42 applications). */
    private static final int OPEN_CRITICAL_DEFECTS = 5;

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final RiskAssessmentRepository assessments;
    private final RiskItemRepository riskItems;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public RiskAssessmentAgent(LegacyCodeAnalysisAgent analysisAgent,
                               RiskAssessmentRepository assessments,
                               RiskItemRepository riskItems,
                               AgentRunService runService,
                               ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.assessments = assessments;
        this.riskItems = riskItems;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Risk Assessment Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        RiskAssessment assessment = assess(app, requestedBy);
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("assessmentId", assessment.getId());
        findings.put("score", assessment.getScore());
        findings.put("level", assessment.getLevel());
        String summary = "Risk for " + app.name() + ": " + assessment.getScore()
                + "/100 (" + assessment.getLevel() + ")";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Computes the score and factors without persisting (used by the Readiness Agent). */
    public ScoredRisk computeScore(ApplicationSummary app) {
        AnalysisResult analysis = analysisAgent.analyze(app);
        List<Map<String, Object>> factors = new ArrayList<>();
        int score = 0;

        int riskLevelPoints = switch (app.riskLevel()) {
            case "HIGH" -> 30;
            case "MEDIUM" -> 15;
            default -> 0;
        };
        score += addFactor(factors, "Inventory risk level " + app.riskLevel(), riskLevelPoints);

        int complexityPoints = analysis.complexityScore() * 3;
        score += addFactor(factors, "Legacy complexity " + analysis.complexityScore() + "/10",
                complexityPoints);

        if (analysis.languages().contains("COBOL")) {
            score += addFactor(factors, "COBOL codebase", 10);
        }
        if (analysis.patterns().contains("soap-endpoint")) {
            score += addFactor(factors, "SOAP endpoint", 8);
        }
        int rulePoints = Math.min(15, analysis.businessRules().size() * 5);
        if (rulePoints > 0) {
            score += addFactor(factors,
                    analysis.businessRules().size() + " hardcoded business rule(s)", rulePoints);
        }
        if (!analysis.hasSamples()) {
            score += addFactor(factors, "No code samples available", 10);
        }
        int defectPoints = switch (app.riskLevel()) {
            case "HIGH" -> 5;
            case "MEDIUM" -> 2;
            default -> 0;
        };
        if (defectPoints > 0) {
            score += addFactor(factors,
                    "Share of " + OPEN_CRITICAL_DEFECTS + " open critical defects", defectPoints);
        }

        score = Math.min(100, score);
        return new ScoredRisk(score, levelFor(score), factors, mitigationsFor(analysis));
    }

    /** Scores and persists a risk assessment for one application. */
    public RiskAssessment assess(ApplicationSummary app, String assessedBy) {
        ScoredRisk scored = computeScore(app);
        RiskAssessment saved = assessments.save(new RiskAssessment(app.name(), scored.score(),
                scored.level(), toJsonList(scored.factors()), toJsonStrings(scored.mitigations()),
                assessedBy));
        generateRiskItems(saved, scored, app);
        return saved;
    }

    /**
     * Generates one {@link RiskItem} per scored factor.
     * The items are the per-risk records behind the aggregate score; the
     * assessment itself is unchanged by this.
     */
    private void generateRiskItems(RiskAssessment assessment, ScoredRisk scored,
                                   ApplicationSummary app) {
        List<Map<String, Object>> factors = scored.factors();
        boolean anyCritical = factors.stream()
                .anyMatch(f -> severityFor(((Number) f.get("points")).intValue())
                        == RiskItem.RiskSeverity.CRITICAL);
        int largestIndex = -1;
        int largestPoints = -1;
        for (int i = 0; i < factors.size(); i++) {
            int points = ((Number) factors.get(i).get("points")).intValue();
            if (points > largestPoints) {
                largestPoints = points;
                largestIndex = i;
            }
        }
        for (int i = 0; i < factors.size(); i++) {
            Map<String, Object> factor = factors.get(i);
            String factorText = String.valueOf(factor.get("factor"));
            int points = ((Number) factor.get("points")).intValue();
            RiskItem.RiskSeverity severity = severityFor(points);
            if (scored.score() >= 85 && !anyCritical && i == largestIndex) {
                severity = RiskItem.RiskSeverity.CRITICAL;
            }
            String category = categoryFor(factorText);
            RiskItem.RiskProbability probability = switch (scored.level()) {
                case "HIGH" -> RiskItem.RiskProbability.HIGH;
                case "MEDIUM" -> RiskItem.RiskProbability.MEDIUM;
                default -> RiskItem.RiskProbability.LOW;
            };
            String riskId = "RSK-%03d".formatted(i + 1);
            String description = factorText + " (" + points + " risk points)";
            String businessImpact = "Contributes " + points + " of the " + scored.score()
                    + "/100 risk score (" + scored.level() + ") for " + app.name()
                    + "; it raises the cost, delay or failure risk of modernizing this application.";
            String evidence = "Risk assessment " + assessment.getId() + ": factor \""
                    + factorText + "\" scored " + points + " points for " + app.name() + ".";
            String mitigation = mitigationFor(factorText, scored.mitigations());
            String owner = ownerFor(category);
            riskItems.save(new RiskItem(assessment.getId(), riskId, app.name(), category,
                    description, severity, probability, businessImpact, evidence, mitigation,
                    owner));
        }
    }

    /** Severity for a factor's points. */
    static RiskItem.RiskSeverity severityFor(int points) {
        if (points >= 25) {
            return RiskItem.RiskSeverity.CRITICAL;
        }
        if (points >= 15) {
            return RiskItem.RiskSeverity.HIGH;
        }
        if (points >= 5) {
            return RiskItem.RiskSeverity.MEDIUM;
        }
        return RiskItem.RiskSeverity.LOW;
    }

    /** Category for a factor's text. */
    static String categoryFor(String factorText) {
        String lower = factorText.toLowerCase();
        if (lower.contains("soap")) {
            return "dependency";
        }
        if (lower.contains("no code samples")) {
            return "data-quality";
        }
        if (lower.contains("cobol") || lower.contains("complexity")) {
            return "technology";
        }
        return "operational";
    }

    /** Owning role for a category. */
    static String ownerFor(String category) {
        return switch (category) {
            case "data-quality" -> "DATA_ENGINEER";
            case "operational" -> "PROJECT_MANAGER";
            case "regulatory" -> "COMPLIANCE_OFFICER";
            default -> "SOLUTION_ARCHITECT";
        };
    }

    /** The mitigation that best matches the factor, or a generic fallback. */
    private String mitigationFor(String factorText, List<String> mitigations) {
        String lower = factorText.toLowerCase();
        for (String mitigation : mitigations) {
            String m = mitigation.toLowerCase();
            if (lower.contains("cobol") && m.contains("cobol")) {
                return mitigation;
            }
            if (lower.contains("soap") && m.contains("soap")) {
                return mitigation;
            }
            if (lower.contains("rule") && m.contains("business rule")) {
                return mitigation;
            }
            if (lower.contains("no code samples") && m.contains("source")) {
                return mitigation;
            }
            if (lower.contains("complexity") && m.contains("split")) {
                return mitigation;
            }
        }
        return "Review this risk with the application owner and record a mitigation plan "
                + "before the next modernization milestone.";
    }

    /** Level for a score: LOW &lt; 40, MEDIUM 40–69, HIGH &gt;= 70. */
    public static String levelFor(int score) {
        if (score >= 70) {
            return "HIGH";
        }
        if (score >= 40) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private int addFactor(List<Map<String, Object>> factors, String factor, int points) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("factor", factor);
        entry.put("points", points);
        factors.add(entry);
        return points;
    }

    private List<String> mitigationsFor(AnalysisResult analysis) {
        List<String> mitigations = new ArrayList<>();
        if (analysis.languages().contains("COBOL")) {
            mitigations.add("Plan the COBOL exit: approve the modernization recommendation before the next release.");
        }
        if (analysis.patterns().contains("soap-endpoint")) {
            mitigations.add("Replace the SOAP endpoint with the REST design from the approved API plan.");
        }
        if (!analysis.businessRules().isEmpty()) {
            mitigations.add("Extract the hardcoded business rules into configuration so changes do not need a code release.");
        }
        if (!analysis.hasSamples()) {
            mitigations.add("Collect the legacy source for this application before relying on the assessment.");
        }
        if (analysis.complexityScore() >= 8) {
            mitigations.add("Split the re-architecture into small, independently testable steps.");
        }
        if (mitigations.isEmpty()) {
            mitigations.add("No specific mitigation needed — keep the application under routine monitoring.");
        }
        return mitigations;
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise risk findings", ex);
        }
    }

    private String toJsonList(List<Map<String, Object>> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise risk factors", ex);
        }
    }

    private String toJsonStrings(List<String> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise risk mitigations", ex);
        }
    }

    /** Score, level, contributing factors and mitigations — no persistence. */
    public record ScoredRisk(int score, String level,
                             List<Map<String, Object>> factors, List<String> mitigations) {
    }
}
