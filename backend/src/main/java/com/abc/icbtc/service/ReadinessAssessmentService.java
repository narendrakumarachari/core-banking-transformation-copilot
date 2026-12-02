package com.abc.icbtc.service;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.ReadinessAssessment;
import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.domain.RiskItem;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.domain.ValidationRun;
import com.abc.icbtc.repository.AgentRunRepository;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.ReadinessAssessmentRepository;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.repository.RiskItemRepository;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.repository.ValidationRunRepository;
import com.abc.icbtc.web.dto.ChecklistItem;
import com.abc.icbtc.web.dto.ReadinessAssessmentResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Read access to readiness assessments (read-only facts — no approve/reject).
 *
 * <p>every response also carries the 13-item go-live
 * readiness checklist, evaluated from LIVE state only at read time —
 * the checklist is never stored, so it always reflects the current
 * approvals, mappings, test cases, validation runs and risk items. Where
 * no live evidence exists, the item is PENDING with detail "no record
 * yet" — a pass is never invented.
 */
@Service
public class ReadinessAssessmentService {

    /** A go-live recommendation is never production authorization. */
    public static final String DISCLAIMER =
            "A go-live recommendation is never production authorization.";

    private final ReadinessAssessmentRepository assessments;
    private final MigrationMappingRepository mappings;
    private final TestCaseRepository testCases;
    private final RecommendationRepository recommendations;
    private final RiskItemRepository riskItems;
    private final ValidationRunRepository validationRuns;
    private final AgentRunRepository agentRuns;
    private final ApprovalService approvalService;
    private final ObjectMapper objectMapper;

    public ReadinessAssessmentService(ReadinessAssessmentRepository assessments,
                                      MigrationMappingRepository mappings,
                                      TestCaseRepository testCases,
                                      RecommendationRepository recommendations,
                                      RiskItemRepository riskItems,
                                      ValidationRunRepository validationRuns,
                                      AgentRunRepository agentRuns,
                                      ApprovalService approvalService,
                                      ObjectMapper objectMapper) {
        this.assessments = assessments;
        this.mappings = mappings;
        this.testCases = testCases;
        this.recommendations = recommendations;
        this.riskItems = riskItems;
        this.validationRuns = validationRuns;
        this.agentRuns = agentRuns;
        this.approvalService = approvalService;
        this.objectMapper = objectMapper;
    }

    public Page<ReadinessAssessmentResponse> list(Pageable pageable, String applicationName) {
        Page<ReadinessAssessment> page;
        if (applicationName != null && !applicationName.isBlank()) {
            page = assessments.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = assessments.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public ReadinessAssessmentResponse get(Long id) {
        ReadinessAssessment assessment = assessments.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Readiness assessment not found: " + id));
        return toResponse(assessment);
    }

    public ReadinessAssessmentResponse toResponse(ReadinessAssessment r) {
        String app = r.getApplicationName();
        List<ChecklistItem> checklist = evaluateChecklist(app);
        List<String> openRisks = openRiskDescriptions(app);
        List<String> requiredApprovals = approvalService.pendingQueue().stream()
                .filter(p -> p.applicationName().equals(app))
                .map(p -> p.title())
                .toList();
        List<String> nextActions = new ArrayList<>();
        for (ChecklistItem item : checklist) {
            if ("FAILED".equals(item.status())) {
                nextActions.add("Resolve " + item.item() + ": " + item.detail());
            } else if ("PENDING".equals(item.status())) {
                nextActions.add("Complete " + item.item() + ": " + item.detail());
            }
        }
        long failed = checklist.stream().filter(i -> "FAILED".equals(i.status())).count();
        long pending = checklist.stream().filter(i -> "PENDING".equals(i.status())).count();
        String goLiveRecommendation;
        if (failed > 0) {
            List<String> failedItems = checklist.stream()
                    .filter(i -> "FAILED".equals(i.status()))
                    .map(ChecklistItem::item).toList();
            goLiveRecommendation = "NO-GO — " + failed + " of 13 readiness checks failed: "
                    + String.join(", ", failedItems);
        } else if (pending > 0) {
            goLiveRecommendation = "NO-GO — " + pending + " of 13 readiness checks still pending";
        } else {
            goLiveRecommendation = "GO — all 13 readiness checks are completed";
        }
        return new ReadinessAssessmentResponse(r.getId(), r.getApplicationName(), r.getScore(),
                parseJson(r.getDimensionsJson()), r.getAssessedBy(), r.getAssessedAt(),
                checklist, openRisks, requiredApprovals, nextActions,
                goLiveRecommendation, DISCLAIMER);
    }

    /**
     * The 13 go-live checks, in the documented order.
     * Each item is COMPLETED / PENDING / FAILED from live state only.
     */
    List<ChecklistItem> evaluateChecklist(String app) {
        List<ChecklistItem> items = new ArrayList<>();
        // 1. Business requirements approval — no live approval record exists yet.
        items.add(pending("business requirements approval", "no record yet"));
        // 2. Application analysis completion — a completed legacy-analysis run.
        Optional<AgentRun> analysis = agentRuns
                .findFirstByAgentTypeAndTargetNameAndStatusOrderByCompletedAtDesc(
                        "legacy-code-analysis", app, AgentRun.AgentRunStatus.COMPLETED);
        items.add(analysis.isPresent()
                ? completed("application analysis completion",
                        "legacy code analysis completed at " + analysis.get().getCompletedAt())
                : pending("application analysis completion", "no record yet"));
        // 3. Architecture approval — COMPLETED only if the app's recommendation is APPROVED.
        Optional<Recommendation> recommendation = recommendations
                .findFirstByApplicationNameOrderByCreatedAtDesc(app);
        items.add(recommendation.map(rec -> switch (rec.getStatus()) {
            case APPROVED -> completed("architecture approval",
                    "recommendation " + rec.getStrategy() + " approved");
            case REJECTED -> failed("architecture approval",
                    "recommendation " + rec.getStrategy() + " rejected");
            case PENDING -> pending("architecture approval",
                    "recommendation " + rec.getStrategy() + " awaiting approval");
        }).orElseGet(() -> pending("architecture approval", "no record yet")));
        // 4. Data mapping approval — from approved/total mappings.
        long mappingTotal = mappings.countByApplicationName(app);
        long mappingApproved = mappings.countByApplicationNameAndStatus(
                app, MigrationMapping.MappingStatus.APPROVED);
        long mappingRejected = mappings.countByApplicationNameAndStatus(
                app, MigrationMapping.MappingStatus.REJECTED);
        items.add(mappingTotal == 0
                ? pending("data mapping approval", "no record yet")
                : mappingApproved == mappingTotal
                        ? completed("data mapping approval",
                                "all " + mappingTotal + " mappings approved")
                        : mappingRejected > 0
                                ? failed("data mapping approval",
                                        mappingRejected + " of " + mappingTotal
                                                + " mappings rejected")
                                : pending("data mapping approval",
                                        mappingApproved + " of " + mappingTotal
                                                + " mappings approved"));
        // 5. Migration validation — from the latest validation run.
        Optional<ValidationRun> latestRun = validationRuns
                .findFirstByApplicationNameOrderByRunAtDesc(app);
        items.add(latestRun.map(run -> run.getFailedCount() > 0
                ? failed("migration validation",
                        run.getFailedCount() + " of " + run.getTotalCount()
                                + " cases failed in the latest validation run")
                : completed("migration validation",
                        run.getPassedCount() + " of " + run.getTotalCount()
                                + " cases passed in the latest validation run"))
                .orElseGet(() -> pending("migration validation", "no record yet")));
        // 6. Code review — no live code-review record exists yet.
        items.add(pending("code review", "no record yet"));
        // 7–9. Testing depth — from approved/executed test cases per category.
        items.add(testCategoryItem("unit testing", TestCase.TestCategory.UNIT, app));
        items.add(testCategoryItem("integration testing", TestCase.TestCategory.INTEGRATION, app));
        items.add(testCategoryItem("regression testing", TestCase.TestCategory.REGRESSION, app));
        // 10. Security assessment — from approved SECURITY test cases.
        items.add(testCategoryItem("security assessment", TestCase.TestCategory.SECURITY, app));
        // 11. Regulatory review — no live regulatory-review record exists yet.
        items.add(pending("regulatory review", "no record yet"));
        // 12. Operational readiness — no live operational-readiness record exists yet.
        items.add(pending("operational readiness", "no record yet"));
        // 13. Open critical risks — from open CRITICAL/HIGH risk items.
        List<RiskItem> allItems = riskItems.findByApplicationName(app);
        List<RiskItem> openCritical = allItems.stream()
                .filter(i -> i.getStatus() != RiskItem.RiskItemStatus.RESOLVED)
                .filter(i -> i.getSeverity() == RiskItem.RiskSeverity.CRITICAL)
                .toList();
        List<RiskItem> openHigh = allItems.stream()
                .filter(i -> i.getStatus() != RiskItem.RiskItemStatus.RESOLVED)
                .filter(i -> i.getSeverity() == RiskItem.RiskSeverity.HIGH)
                .toList();
        items.add(allItems.isEmpty()
                ? pending("open critical risks", "no record yet")
                : !openCritical.isEmpty()
                        ? failed("open critical risks",
                                openCritical.size() + " open critical risk(s)")
                        : !openHigh.isEmpty()
                                ? pending("open critical risks",
                                        openHigh.size() + " open high risk(s)")
                                : completed("open critical risks",
                                        "no open critical or high risks"));
        return items;
    }

    /** One testing-depth check from approved/total test cases of a category. */
    private ChecklistItem testCategoryItem(String label, TestCase.TestCategory category, String app) {
        long total = testCases.countByApplicationNameAndCategory(app, category);
        long approved = testCases.countByApplicationNameAndCategoryAndStatus(
                app, category, TestCase.TestCaseStatus.APPROVED);
        long rejected = testCases.countByApplicationNameAndCategoryAndStatus(
                app, category, TestCase.TestCaseStatus.REJECTED);
        if (total == 0) {
            return pending(label, "no record yet");
        }
        if (rejected > 0) {
            return failed(label, rejected + " of " + total + " " + category.name().toLowerCase()
                    + " test case(s) rejected");
        }
        if (approved == total) {
            return completed(label, "all " + total + " " + category.name().toLowerCase()
                    + " test case(s) approved");
        }
        return pending(label, approved + " of " + total + " " + category.name().toLowerCase()
                + " test case(s) approved");
    }

    /** Open CRITICAL/HIGH risk items, as "RSK-001: description" strings. */
    private List<String> openRiskDescriptions(String app) {
        return riskItems.findByApplicationName(app).stream()
                .filter(i -> i.getStatus() != RiskItem.RiskItemStatus.RESOLVED)
                .filter(i -> i.getSeverity() == RiskItem.RiskSeverity.CRITICAL
                        || i.getSeverity() == RiskItem.RiskSeverity.HIGH)
                .map(i -> i.getRiskId() + ": " + i.getDescription())
                .toList();
    }

    private ChecklistItem completed(String item, String detail) {
        return new ChecklistItem(item, "COMPLETED", detail);
    }

    private ChecklistItem pending(String item, String detail) {
        return new ChecklistItem(item, "PENDING", detail);
    }

    private ChecklistItem failed(String item, String detail) {
        return new ChecklistItem(item, "FAILED", detail);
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
}
