package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.ReadinessAssessment;
import com.abc.icbtc.repository.AgentRunRepository;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.ReadinessAssessmentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * dashboard KPIs are computed from live system state,
 * with the figures that still have no live source honestly labelled
 * "synthetic". Runs on the default (H2) profile with the seeded demo
 * data. Each test runs in a transaction that rolls back.
 */
@SpringBootTest
@Transactional
class DashboardServiceTest {

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private AgentRunRepository agentRuns;

    @Autowired
    private MigrationMappingRepository mappings;

    @Autowired
    private ReadinessAssessmentRepository readinessAssessments;

    @Test
    void freshSystemShowsLiveZerosAndSyntheticSeededFigures() {
        var summary = dashboardService.getSummary();

        // No live source yet: seeded figures, labelled synthetic.
        assertThat(summary.totalLegacyApplications()).isEqualTo(42);
        assertThat(summary.migrationCompletionPct()).isEqualTo(34);
        assertThat(summary.testPassRatePct()).isEqualTo(87);
        assertThat(summary.openCriticalDefects()).isEqualTo(5);
        assertThat(summary.overallReadinessPct()).isEqualTo(41);
        assertThat(summary.sources()).containsEntry("totalLegacyApplications", "synthetic");
        assertThat(summary.sources()).containsEntry("migrationCompletionPct", "synthetic");
        assertThat(summary.sources()).containsEntry("testPassRatePct", "synthetic");
        assertThat(summary.sources()).containsEntry("openCriticalDefects", "synthetic");
        assertThat(summary.sources()).containsEntry("overallReadinessPct", "synthetic");

        // Live from the inventory (3 IN_MODERNIZATION, 3 HIGH of 8 apps).
        assertThat(summary.applicationsInModernization()).isEqualTo(3);
        assertThat(summary.highRiskApplications()).isEqualTo(3);
        assertThat(summary.riskDistribution().low()).isEqualTo(2);
        assertThat(summary.riskDistribution().medium()).isEqualTo(3);
        assertThat(summary.riskDistribution().high()).isEqualTo(3);
        assertThat(summary.sources()).containsEntry("applicationsInModernization", "live");
        assertThat(summary.sources()).containsEntry("highRiskApplications", "live");
        assertThat(summary.sources()).containsEntry("riskDistribution", "live");

        // Live from the (empty) runtime records: nothing analysed, nothing
        // pending, no mappings, no activities.
        assertThat(summary.applicationsAnalyzed()).isEqualTo(0);
        assertThat(summary.pendingApprovals()).isEqualTo(0);
        assertThat(summary.dataMigrationProgressPct()).isEqualTo(0);
        assertThat(summary.recentAiActivities()).isEmpty();
        assertThat(summary.sources()).containsEntry("applicationsAnalyzed", "live");
        assertThat(summary.sources()).containsEntry("pendingApprovals", "live");
        assertThat(summary.sources()).containsEntry("dataMigrationProgressPct", "live");

        // Alerts are derived, not fixed strings: the 3 HIGH-risk apps have
        // no approved recommendation yet; nothing else is pending.
        assertThat(summary.alerts()).hasSize(1);
        assertThat(summary.alerts().get(0)).contains("3 high-risk applications");
        assertThat(summary.alerts().get(0)).contains("no approved modernization strategy");
    }

    @Test
    void kpisFollowLiveStateOnceRunsMappingsAndAssessmentsExist() {
        AgentRun run = new AgentRun("legacy-code-analysis", "APPLICATION", 2L,
                "Payment Engine", "admin@abcbank.demo");
        run.setStatus(AgentRun.AgentRunStatus.COMPLETED);
        run.setSummary("Analyzed 83 lines across 3 samples (COBOL, Java); complexity 9/10");
        run.setCompletedAt(Instant.now());
        agentRuns.save(run);

        for (int i = 0; i < 4; i++) {
            MigrationMapping mapping = new MigrationMapping("Savings Account",
                    "SRC_" + i, "Account", "field" + i, "DIRECT_COPY", BigDecimal.valueOf(0.9));
            if (i == 0) {
                mapping.setStatus(MigrationMapping.MappingStatus.APPROVED);
            }
            mappings.save(mapping);
        }

        readinessAssessments.save(new ReadinessAssessment(
                "Payment Engine", 20, "{}", "admin@abcbank.demo"));
        readinessAssessments.save(new ReadinessAssessment(
                "Savings Account", 40, "{}", "admin@abcbank.demo"));

        var summary = dashboardService.getSummary();

        assertThat(summary.applicationsAnalyzed()).isEqualTo(1);
        // The 3 PENDING mappings I saved are pending approvals.
        assertThat(summary.pendingApprovals()).isEqualTo(3);
        // 1 of 4 mappings approved.
        assertThat(summary.dataMigrationProgressPct()).isEqualTo(25);
        // Mean of 20 and 40, now a live figure.
        assertThat(summary.overallReadinessPct()).isEqualTo(30);
        assertThat(summary.sources()).containsEntry("overallReadinessPct", "live");
        assertThat(summary.recentAiActivities()).hasSize(1);
        assertThat(summary.recentAiActivities().get(0))
                .contains("Legacy Code Analysis Agent")
                .contains("Payment Engine");
        // Three live alerts: high-risk apps without an approved strategy,
        // the 3 pending approvals, and migration at 25% (behind the 40%
        // milestone).
        assertThat(summary.alerts()).hasSize(3);
        assertThat(summary.alerts()).anyMatch(a -> a.contains("Data migration is at 25%"));
        assertThat(summary.alerts()).anyMatch(a -> a.contains("high-risk applications"));
        assertThat(summary.alerts()).anyMatch(a -> a.contains("3 approvals are pending"));
    }
}
