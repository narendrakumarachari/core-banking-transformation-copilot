package com.abc.icbtc.web.dto;

/**
 * Transformation dashboard KPIs.
 *
 * <p>most figures are now computed from live system state
 * (agent runs, the approval queue, migration mappings, readiness
 * assessments, the application inventory). A few KPIs still have no live
 * source — the seeded estate size, the migration-completion series, the
 * test pass rate and the open-defect count — and those keep their seeded
 * values, honestly labelled. {@link #sources} maps every KPI field name
 * to {@code "live"} or {@code "synthetic"} so the UI can label each figure
 * instead of silently presenting constants as measurements.
 */
public record DashboardSummary(
        int totalLegacyApplications,
        int applicationsAnalyzed,
        int applicationsInModernization,
        int migrationCompletionPct,
        int highRiskApplications,
        int pendingApprovals,
        int dataMigrationProgressPct,
        int testPassRatePct,
        int openCriticalDefects,
        int overallReadinessPct,
        java.util.List<MigrationProgressPoint> migrationProgress,
        java.util.List<String> recentAiActivities,
        java.util.List<String> alerts,
        /** Live counts of inventoried applications per risk level. */
        RiskDistribution riskDistribution,
        /** Per-KPI source label: {@code "live"} or {@code "synthetic"}. */
        java.util.Map<String, String> sources) {
}
