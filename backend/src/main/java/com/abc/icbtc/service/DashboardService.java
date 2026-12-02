package com.abc.icbtc.service;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.ReadinessAssessment;
import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.repository.AgentRunRepository;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.ReadinessAssessmentRepository;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.abc.icbtc.web.dto.DashboardSummary;
import com.abc.icbtc.web.dto.MigrationProgressPoint;
import com.abc.icbtc.web.dto.RiskDistribution;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transformation dashboard KPIs.
 *
 * <p>shipped these as hard-coded constants. They are now computed
 * from live system state wherever a live source exists:
 *
 * <ul>
 *   <li>applications analyzed — distinct applications with at least one
 *       COMPLETED agent run;
 *   <li>applications in modernization / high-risk applications / risk
 *       distribution — the application inventory;
 *   <li>pending approvals — the live {@link ApprovalService} queue;
 *   <li>data migration progress — approved / total migration mappings;
 *   <li>overall readiness — mean of the live readiness assessment scores;
 *   <li>recent AI activities — the newest completed agent runs;
 *   <li>alerts — derived from live state (high-risk apps without an
 *       approved strategy, pending/escalated approvals, migration behind
 *       its milestone).
 * </ul>
 *
 * <p>Four figures still have no live source and keep their seeded values,
 * honestly labelled {@code "synthetic"} in {@link DashboardSummary#sources}:
 * the estate size (42 legacy applications, only 8 inventoried in detail),
 * the migration-completion series (no history table exists yet), the test
 * pass rate (generated test cases are never executed) and the open
 * critical-defect count (no defect model exists yet). When a live source
 * appears, the figure and its label move to {@code "live"} together —
 * a constant is never again presented as a measurement.
 */
@Service
public class DashboardService {

    /** Seeded estate size; the inventory covers 8 applications in detail. */
    private static final int SEEDED_TOTAL_LEGACY_APPLICATIONS = 42;
    /** Seeded migration completion; no history table exists yet. */
    private static final int SEEDED_MIGRATION_COMPLETION_PCT = 34;
    /** Seeded test pass rate; generated test cases are never executed. */
    private static final int SEEDED_TEST_PASS_RATE_PCT = 87;
    /** Seeded open critical defects; no defect model exists yet. */
    private static final int SEEDED_OPEN_CRITICAL_DEFECTS = 5;

    private com.abc.icbtc.repository.ValidationRunRepository validationRuns;
    private com.abc.icbtc.repository.ValidationResultRepository validationResults;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setValidationRepositories(com.abc.icbtc.repository.ValidationRunRepository runs,
                                   com.abc.icbtc.repository.ValidationResultRepository results) {
        this.validationRuns = runs;
        this.validationResults = results;
    }

    /**
     * once executable validations have run, the defect and pass-rate
     * KPIs come from their latest results per application (labelled "live")
     * instead of the seeded constants. Returns {failed, total}.
     */
    int[] liveValidationTotals() {
        if (validationRuns == null || validationResults == null) {
            return new int[]{0, 0};
        }
        int failed = 0;
        int total = 0;
        for (var app : inventoryService.listApplications()) {
            var run = validationRuns.findFirstByApplicationNameOrderByRunAtDesc(app.name());
            if (run.isPresent()) {
                for (var r : validationResults.findByValidationRunIdOrderByIdAsc(run.get().getId())) {
                    total++;
                    failed += r.isPassed() ? 0 : 1;
                }
            }
        }
        return new int[]{failed, total};
    }
    /** Seeded overall readiness, used only until the first live assessment. */
    private static final int SEEDED_OVERALL_READINESS_PCT = 41;
    /** Quarterly data-migration milestone the alert compares against. */
    private static final int MIGRATION_MILESTONE_PCT = 40;

    private static final Map<String, String> AGENT_LABELS = Map.of(
            "legacy-code-analysis", "Legacy Code Analysis Agent",
            "modernization-recommendation", "Modernization Recommendation Agent",
            "data-migration", "Data Migration Agent",
            "api-modernization", "API Modernization Agent",
            "testing", "Testing Agent",
            "risk-assessment", "Risk Assessment Agent",
            "readiness", "Transformation Readiness Agent",
            "business-analysis", "Business Analysis Agent");

    private final ApplicationInventoryService inventoryService;
    private final AgentRunRepository agentRuns;
    private final ApprovalService approvalService;
    private final MigrationMappingRepository mappings;
    private final ReadinessAssessmentRepository readinessAssessments;
    private final RecommendationRepository recommendations;

    public DashboardService(ApplicationInventoryService inventoryService,
                            AgentRunRepository agentRuns,
                            ApprovalService approvalService,
                            MigrationMappingRepository mappings,
                            ReadinessAssessmentRepository readinessAssessments,
                            RecommendationRepository recommendations) {
        this.inventoryService = inventoryService;
        this.agentRuns = agentRuns;
        this.approvalService = approvalService;
        this.mappings = mappings;
        this.readinessAssessments = readinessAssessments;
        this.recommendations = recommendations;
    }

    @Transactional(readOnly = true)
    public DashboardSummary getSummary() {
        List<ApplicationSummary> inventory = inventoryService.listApplications();

        int analyzed = (int) agentRuns.countDistinctTargetNameByStatus(
                AgentRun.AgentRunStatus.COMPLETED);
        int inModernization = (int) inventory.stream()
                .filter(a -> "IN_MODERNIZATION".equals(a.status())).count();
        int highRisk = (int) inventory.stream()
                .filter(a -> "HIGH".equals(a.riskLevel())).count();
        RiskDistribution riskDistribution = new RiskDistribution(
                (int) inventory.stream().filter(a -> "LOW".equals(a.riskLevel())).count(),
                (int) inventory.stream().filter(a -> "MEDIUM".equals(a.riskLevel())).count(),
                highRisk);

        int pending = approvalService.pendingQueue().size();
        int escalated = approvalService.escalated().size();

        long totalMappings = mappings.count();
        long approvedMappings = mappings.countByStatus(MigrationMapping.MappingStatus.APPROVED);
        int dataMigrationProgressPct = totalMappings == 0
                ? 0 : (int) Math.round(100.0 * approvedMappings / totalMappings);

        List<ReadinessAssessment> assessments = readinessAssessments.findAll();
        int overallReadinessPct;
        String readinessSource;
        if (assessments.isEmpty()) {
            overallReadinessPct = SEEDED_OVERALL_READINESS_PCT;
            readinessSource = "synthetic";
        } else {
            overallReadinessPct = (int) Math.round(assessments.stream()
                    .mapToInt(ReadinessAssessment::getScore).average().orElse(0));
            readinessSource = "live";
        }

        List<String> activities = recentActivities();
        List<String> alerts = buildAlerts(inventory, pending, escalated,
                totalMappings, dataMigrationProgressPct);

        Map<String, String> sources = new LinkedHashMap<>();
        sources.put("totalLegacyApplications", "synthetic");
        sources.put("applicationsAnalyzed", "live");
        sources.put("applicationsInModernization", "live");
        sources.put("migrationCompletionPct", "synthetic");
        sources.put("highRiskApplications", "live");
        sources.put("pendingApprovals", "live");
        sources.put("dataMigrationProgressPct", "live");
        int[] live = liveValidationTotals();
        boolean liveTests = live[1] > 0;
        sources.put("testPassRatePct", liveTests ? "live" : "synthetic");
        sources.put("openCriticalDefects", liveTests ? "live" : "synthetic");
        sources.put("overallReadinessPct", readinessSource);
        sources.put("riskDistribution", "live");
        sources.put("recentAiActivities", "live");
        sources.put("alerts", "live");

        return new DashboardSummary(
                SEEDED_TOTAL_LEGACY_APPLICATIONS,
                analyzed,
                inModernization,
                SEEDED_MIGRATION_COMPLETION_PCT,
                highRisk,
                pending,
                dataMigrationProgressPct,
                liveTests ? (int) Math.round(100.0 * (live[1] - live[0]) / live[1]) : SEEDED_TEST_PASS_RATE_PCT,
                liveTests ? live[0] : SEEDED_OPEN_CRITICAL_DEFECTS,
                overallReadinessPct,
                // Seeded completion series (no history table yet); last point
                // matches SEEDED_MIGRATION_COMPLETION_PCT.
                List.of(
                        new MigrationProgressPoint("Jun", 12),
                        new MigrationProgressPoint("Jul", 19),
                        new MigrationProgressPoint("Aug", 26),
                        new MigrationProgressPoint("Sep", 30),
                        new MigrationProgressPoint("Oct", 33),
                        new MigrationProgressPoint("Nov", 34)
                ),
                activities,
                alerts,
                riskDistribution,
                sources);
    }

    /** Newest completed agent runs, newest first, at most 5. */
    private List<String> recentActivities() {
        return agentRuns.findByStatusOrderByCompletedAtDesc(
                        AgentRun.AgentRunStatus.COMPLETED, PageRequest.of(0, 5)).stream()
                .map(run -> {
                    String label = AGENT_LABELS.getOrDefault(run.getAgentType(), run.getAgentType());
                    String summary = run.getSummary();
                    if (summary == null || summary.isBlank()) {
                        return label + " completed for " + run.getTargetName();
                    }
                    // Some summaries already name the target ("Risk for Payment
                    // Engine: ..."); name it only when the summary does not.
                    if (summary.contains(run.getTargetName())) {
                        return label + " — " + summary;
                    }
                    return label + " — " + run.getTargetName() + ": " + summary;
                })
                .toList();
    }

    /** Alerts derived from live state; empty when nothing needs attention. */
    private List<String> buildAlerts(List<ApplicationSummary> inventory, int pending,
                                     int escalated, long totalMappings, int migrationPct) {
        List<String> alerts = new ArrayList<>();
        long highRiskWithoutStrategy = inventory.stream()
                .filter(a -> "HIGH".equals(a.riskLevel()))
                .filter(a -> recommendations.countByApplicationNameAndStatus(
                        a.name(), Recommendation.RecommendationStatus.APPROVED) == 0)
                .count();
        if (highRiskWithoutStrategy > 0) {
            alerts.add(highRiskWithoutStrategy + " high-risk application"
                    + (highRiskWithoutStrategy == 1 ? " has" : "s have")
                    + " no approved modernization strategy yet");
        }
        if (pending > 0) {
            alerts.add(pending + " approval" + (pending == 1 ? " is" : "s are") + " pending"
                    + (escalated > 0
                            ? ", " + escalated + " of them older than 7 days"
                            : ""));
        }
        if (totalMappings > 0 && migrationPct < MIGRATION_MILESTONE_PCT) {
            alerts.add("Data migration is at " + migrationPct + "% — behind the "
                    + MIGRATION_MILESTONE_PCT + "% milestone for this quarter");
        }
        return alerts;
    }
}
