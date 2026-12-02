package com.abc.icbtc.service;

import com.abc.icbtc.service.ai.DataQualityClient;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business-value KPIs measured from what the platform has actually recorded
 * (no illustrative numbers): every value carries its sample size and the
 * table it was computed from, so the panel can see where it comes from.
 * Plain SQL keeps it identical on PostgreSQL and H2.
 */
@Service
public class ValueMetricsService {

    /** One measured KPI. {@code value} is null when nothing has been recorded yet. */
    public record Kpi(String key, String label, Double value, String unit, long sample,
            String source, String note) {
    }

    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final DataQualityClient dataQuality;

    public ValueMetricsService(JdbcTemplate jdbc, AuditService auditService, DataQualityClient dataQuality) {
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.dataQuality = dataQuality;
    }

    @Transactional(readOnly = true)
    public List<Kpi> measure() {
        List<Kpi> kpis = new ArrayList<>();

        // 1. Impact-analysis lead time: requirement analysed -> final human decision.
        List<Double> leadMinutes = jdbc.query(
                "SELECT ra.created_at AS created_at, MAX(ad.decided_at) AS decided_at "
                        + "FROM requirement_analyses ra JOIN approval_decisions ad "
                        + "ON ad.target_type = 'REQUIREMENT_ANALYSIS' AND ad.target_id = ra.id "
                        + "WHERE ra.status IN ('APPROVED', 'REJECTED') GROUP BY ra.id, ra.created_at",
                (rs, i) -> minutesBetween(rs.getTimestamp("created_at"), rs.getTimestamp("decided_at")));
        kpis.add(new Kpi("impactLeadTime", "Impact-analysis lead time (median)", median(leadMinutes), "minutes",
                leadMinutes.size(), "requirement_analyses + approval_decisions",
                "Requirement analysed to final approval decision. Manual baseline is typically days."));

        // 2. Copilot end-to-end duration and AI share of steps.
        List<Double> durations = jdbc.query("SELECT duration_ms FROM copilot_runs",
                (rs, i) -> rs.getLong(1) / 1000.0);
        kpis.add(new Kpi("copilotDuration", "Copilot evidence pack, end to end (median)", median(durations),
                "seconds", durations.size(), "copilot_runs",
                "Impact, regulation, data quality, risk and tests for one requirement."));
        Map<String, Object> steps = jdbc.queryForMap(
                "SELECT COALESCE(SUM(ai_steps), 0) AS ai, COALESCE(SUM(rule_steps), 0) AS rules FROM copilot_runs");
        long ai = ((Number) steps.get("ai")).longValue();
        long rules = ((Number) steps.get("rules")).longValue();
        kpis.add(new Kpi("aiStepShare", "Copilot steps produced by the LLM", ai + rules == 0 ? null : 100.0 * ai / (ai + rules),
                "%", ai + rules, "copilot_runs", "The rest are rule-engine steps (labelled as such)."));

        // 3. Requirement gaps caught before build.
        List<String> results = jdbc.query("SELECT result_json FROM requirement_analyses WHERE result_json IS NOT NULL",
                (rs, i) -> rs.getString(1));
        double gaps = results.stream().mapToInt(ValueMetricsService::countGaps).sum();
        kpis.add(new Kpi("gapsPerRequirement", "Requirement gaps caught before build (avg)",
                results.isEmpty() ? null : gaps / results.size(), "gaps / requirement", results.size(),
                "requirement_analyses", "Missing acceptance criteria, contradictions, unstated volumes, etc."));

        // 4. Migration mappings: human acceptance and review turnaround.
        Map<String, Object> m = jdbc.queryForMap(
                "SELECT SUM(CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END) AS approved, "
                        + "SUM(CASE WHEN status = 'REJECTED' THEN 1 ELSE 0 END) AS rejected, COUNT(*) AS total "
                        + "FROM migration_mappings");
        long approved = num(m.get("approved"));
        long rejected = num(m.get("rejected"));
        kpis.add(new Kpi("mappingAcceptance", "Suggested mappings accepted by reviewers",
                approved + rejected == 0 ? null : 100.0 * approved / (approved + rejected), "%", approved + rejected,
                "migration_mappings", num(m.get("total")) + " mapping(s) on record; each needs a human decision."));
        List<Double> review = jdbc.query(
                "SELECT created_at, reviewed_at FROM migration_mappings WHERE reviewed_at IS NOT NULL",
                (rs, i) -> minutesBetween(rs.getTimestamp(1), rs.getTimestamp(2)));
        kpis.add(new Kpi("mappingReviewTime", "Mapping review turnaround (median)", median(review), "minutes",
                review.size(), "migration_mappings", "Suggestion created to reviewer decision."));

        // 5. Knowledge assistant: answers with citations and user-rated helpfulness.
        Map<String, Object> asks = jdbc.queryForMap(
                "SELECT COUNT(*) AS total, SUM(CASE WHEN citations_json IS NOT NULL AND citations_json <> '[]' "
                        + "THEN 1 ELSE 0 END) AS cited FROM ask_records");
        long totalAsks = num(asks.get("total"));
        kpis.add(new Kpi("citedAnswers", "Knowledge answers backed by citations",
                totalAsks == 0 ? null : 100.0 * num(asks.get("cited")) / totalAsks, "%", totalAsks, "ask_records",
                "Answers without evidence are refused rather than invented."));
        Map<String, Object> fb = jdbc.queryForMap(
                "SELECT COUNT(*) AS total, SUM(CASE WHEN helpful THEN 1 ELSE 0 END) AS helpful FROM knowledge_feedback");
        long totalFb = num(fb.get("total"));
        kpis.add(new Kpi("helpfulAnswers", "Answers rated helpful by users",
                totalFb == 0 ? null : 100.0 * num(fb.get("helpful")) / totalFb, "%", totalFb, "knowledge_feedback",
                "Thumbs up / down on each answer."));

        // 6. Data defects found before mock conversion (data-quality-service).
        Object critical = dataQuality.summary().map(s -> s.get("criticalIssues")).orElse(null);
        kpis.add(new Kpi("dataDefects", "Critical legacy-data defects found before conversion",
                critical instanceof Number n ? n.doubleValue() : null, "findings",
                critical instanceof Number ? 1 : 0, "data-quality-service profile",
                critical == null ? "Data-quality service not reachable." : "From profiling the staged legacy extract."));

        // 7. Governance: audit trail integrity.
        AuditChainVerification chain = auditService.verifyChain();
        kpis.add(new Kpi("auditIntegrity", "Audit rows verified tamper-free", chain.intact() ? 100.0 : 0.0, "%",
                chain.chainedRows(), "audit_events (hash chain)", chain.message()));
        return kpis;
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    private static int countGaps(String json) {
        try {
            com.fasterxml.jackson.databind.JsonNode gaps = JSON.readTree(json).findValue("gaps");
            return gaps != null && gaps.isArray() ? gaps.size() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0;
    }

    private static double minutesBetween(Timestamp from, Timestamp to) {
        if (from == null || to == null) {
            return 0;
        }
        return Math.max(0, Duration.between(from.toInstant(), to.toInstant()).toMillis() / 60000.0);
    }

    static Double median(List<Double> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Double> sorted = values.stream().sorted().toList();
        int mid = sorted.size() / 2;
        double v = sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2;
        return Double.valueOf(String.format(Locale.ROOT, "%.2f", v));
    }
}
