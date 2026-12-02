package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.CopilotRun;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.repository.CopilotRunRepository;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.service.ApprovalPolicy;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.events.EventPublisher;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * The flagship copilot flow (gaps C1, C3, G): one requirement in, a chain of
 * evidence-backed steps, a human approval gate, and an audit trail. Each step
 * records whether the LLM or the rule engine produced it, so the UI can show
 * the intermediate results and their provenance:
 * <ol>
 *   <li>knowledge - evidence retrieved from the knowledge base</li>
 *   <li>impact - affected systems, entities, APIs, gaps, contradictions</li>
 *   <li>regulatory - relevant regulations and obligations</li>
 *   <li>cross-domain - knock-on effects across accounts/payments/lending</li>
 *   <li>mappings - migration mappings for the affected applications</li>
 *   <li>data-quality - legacy data issues (data-quality microservice)</li>
 *   <li>risk - why/impact narrative and strategy alternatives</li>
 *   <li>tests - generated test cases and coverage gaps (persisted PENDING)</li>
 *   <li>approval - the analysis and tests wait for human approval</li>
 * </ol>
 * Completion is published as a COPILOT_RUN_COMPLETED event; the notification
 * microservice tells the approvers.
 */
@Service
public class CopilotService {

    private final RequirementAnalysisService requirements;
    private final TestGenerationService testGeneration;
    private final RiskInsightService riskInsight;
    private final MigrationMappingRepository mappings;
    private final DataQualityClient dataQuality;
    private final CopilotRunRepository runs;
    private final ApprovalPolicy approvalPolicy;
    private final EventPublisher eventPublisher;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public CopilotService(RequirementAnalysisService requirements, TestGenerationService testGeneration,
                          RiskInsightService riskInsight, MigrationMappingRepository mappings,
                          DataQualityClient dataQuality, CopilotRunRepository runs, ApprovalPolicy approvalPolicy,
                          EventPublisher eventPublisher, AuditService auditService, ObjectMapper objectMapper) {
        this.requirements = requirements;
        this.testGeneration = testGeneration;
        this.riskInsight = riskInsight;
        this.mappings = mappings;
        this.dataQuality = dataQuality;
        this.runs = runs;
        this.approvalPolicy = approvalPolicy;
        this.eventPublisher = eventPublisher;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record Step(String key, String title, String status, String generatedBy, String provenance,
                       long durationMs, String summary, Object data) {
    }

    public record RunView(Long id, String title, String traceId, String requestedBy, String requestedAt,
                          long durationMs, int aiSteps, int ruleSteps, Long requirementAnalysisId,
                          List<Step> steps) {
    }

    public RunView run(String title, String requirementText, String username) {
        long started = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        List<Step> steps = new ArrayList<>();

        long t0 = System.currentTimeMillis();
        RequirementAnalysisService.AnalysisView analysis = requirements.analyze(title, requirementText, username);
        RequirementAnalysisService.Impact impact = analysis.impact();
        long impactMs = System.currentTimeMillis() - t0;
        AiReasoner.Provenance p = impact.provenance();

        steps.add(new Step("knowledge", "Evidence from the knowledge base", "DONE", "RETRIEVAL",
                "Retrieval (concept-expanded embeddings)", 0,
                impact.evidence().size() + " supporting passage(s): " + impact.evidence().stream()
                        .map(RequirementAnalysisService.Evidence::documentTitle).distinct()
                        .collect(Collectors.joining(", ")), impact.evidence()));
        steps.add(new Step("impact", "Impact analysis", "DONE", p.generatedBy(), p.label(), impactMs,
                impact.summary(), Map.of("affectedSystems", impact.affectedSystems(),
                "affectedEntities", impact.affectedEntities(), "affectedApis", impact.affectedApis(),
                "gaps", impact.gaps(), "contradictions", impact.contradictions(),
                "validationNotes", impact.validationNotes())));
        steps.add(new Step("regulatory", "Regulatory considerations", "DONE", "RULE_ENGINE",
                "Regulatory catalog v1", 0, impact.regulations().size() + " relevant regulation(s): "
                + impact.regulations().stream().map(RequirementAnalysisService.RegulatoryItem::id)
                        .collect(Collectors.joining(", ")) + ". " + impact.regulatoryDisclaimer(),
                impact.regulations()));
        steps.add(new Step("cross-domain", "Cross-domain impact", "DONE", "RULE_ENGINE",
                "Domain dependency model v1", 0, impact.crossDomainImpacts().size()
                + " downstream dependency(ies)", impact.crossDomainImpacts()));

        steps.add(timed("mappings", "Migration mappings for affected systems", () -> {
            Map<String, Object> byApp = new LinkedHashMap<>();
            int total = 0;
            for (var s : impact.affectedSystems()) {
                List<MigrationMapping> list = mappings.findByApplicationName(s.name(), Pageable.ofSize(200))
                        .getContent();
                total += list.size();
                byApp.put(s.name(), Map.of("total", list.size(),
                        "byStatus", list.stream().collect(Collectors.groupingBy(m -> m.getStatus().name(),
                                Collectors.counting())),
                        "byGenerator", list.stream().collect(Collectors.groupingBy(MigrationMapping::getGeneratedBy,
                                Collectors.counting()))));
            }
            return new Object[]{total + " mapping(s) across " + byApp.size() + " affected system(s)", byApp};
        }));

        long tDq = System.currentTimeMillis();
        var dq = dataQuality.summary();
        steps.add(dq.isPresent()
                ? new Step("data-quality", "Legacy data quality", "DONE", "RULE_ENGINE",
                        "data-quality-service profiling rules v1", System.currentTimeMillis() - tDq,
                        String.valueOf(dq.get().getOrDefault("headline", "Profiling complete")), dq.get())
                : new Step("data-quality", "Legacy data quality", "SKIPPED", "RULE_ENGINE", "-",
                        System.currentTimeMillis() - tDq,
                        "data-quality-service is not reachable; start it to include legacy data issues.", null));

        String primary = impact.primaryApplication();
        if (primary != null) {
            long tr = System.currentTimeMillis();
            RiskInsightService.Insight insight = riskInsight.insight(primary);
            steps.add(new Step("risk", "Risk and alternatives for " + primary, "DONE",
                    insight.provenance().generatedBy(), insight.provenance().label(), System.currentTimeMillis() - tr,
                    insight.narrative().why(), insight));
        } else {
            steps.add(new Step("risk", "Risk and alternatives", "SKIPPED", "RULE_ENGINE", "-", 0,
                    "No affected system identified, so no application risk to assess.", null));
        }

        long tt = System.currentTimeMillis();
        TestGenerationService.Generation tests = testGeneration.generate("REQ-" + analysis.id(), requirementText,
                primary, true, username);
        steps.add(new Step("tests", "Generated tests and coverage", "DONE", tests.provenance().generatedBy(),
                tests.provenance().label(), System.currentTimeMillis() - tt,
                tests.tests().size() + " test(s), clause coverage " + tests.coveragePct() + "%"
                        + (tests.uncoveredClauses().isEmpty() ? "" : "; uncovered: " + tests.uncoveredClauses().size()),
                tests));

        int required = approvalPolicy.requiredApprovals(primary);
        steps.add(new Step("approval", "Human approval gate", "PENDING", "HUMAN", "Approval policy", 0,
                "Requirement analysis " + analysis.id() + " and " + tests.tests().size()
                        + " generated test(s) await approval (" + required + " approver(s) required).",
                Map.of("requirementAnalysisId", analysis.id(), "testCaseIds",
                        tests.tests().stream().map(TestGenerationService.GeneratedTest::testCaseId).toList(),
                        "approvalsRequired", required)));

        int ai = (int) steps.stream().filter(s -> "LLM".equals(s.generatedBy())).count();
        int rules = (int) steps.stream().filter(s -> "RULE_ENGINE".equals(s.generatedBy())).count();
        CopilotRun run = new CopilotRun(analysis.title(), traceId, username);
        run.setRequirementAnalysisId(analysis.id());
        run.setAiSteps(ai);
        run.setRuleSteps(rules);
        run.setDurationMs(System.currentTimeMillis() - started);
        run.setStepsJson(toJson(steps));
        CopilotRun saved = runs.save(run);
        auditService.record(username, "COPILOT_RUN", "Copilot run " + saved.getId() + " (trace " + traceId
                + "): " + ai + " AI step(s), " + rules + " rule step(s)");
        try {
            eventPublisher.publish(EventPublisher.COPILOT_RUN_COMPLETED, objectMapper.writeValueAsString(Map.of(
                    "runId", saved.getId(), "requirementAnalysisId", analysis.id(), "title", analysis.title(),
                    "application", primary == null ? "" : primary, "requestedBy", username,
                    "pendingTests", tests.tests().size(), "approvalsRequired", required, "traceId", traceId)));
        } catch (Exception ignored) {
            // Publishing never breaks the request (EventPublisher contract).
        }
        return view(saved);
    }

    public List<RunView> recent() {
        return runs.findTop20ByOrderByRequestedAtDesc().stream().map(this::view).toList();
    }

    public RunView get(Long id) {
        return view(runs.findById(id).orElseThrow(() -> new NoSuchElementException("Copilot run " + id
                + " not found")));
    }

    private Step timed(String key, String title, Supplier<Object[]> body) {
        long t = System.currentTimeMillis();
        try {
            Object[] r = body.get();
            return new Step(key, title, "DONE", "RULE_ENGINE", "Repository query", System.currentTimeMillis() - t,
                    (String) r[0], r[1]);
        } catch (RuntimeException ex) {
            return new Step(key, title, "FAILED", "RULE_ENGINE", "-", System.currentTimeMillis() - t,
                    "Step failed: " + ex.getClass().getSimpleName(), null);
        }
    }

    private RunView view(CopilotRun r) {
        List<Step> steps;
        try {
            steps = r.getStepsJson() == null ? List.of()
                    : objectMapper.readValue(r.getStepsJson(), new TypeReference<List<Step>>() { });
        } catch (Exception ex) {
            steps = List.of();
        }
        return new RunView(r.getId(), r.getTitle(), r.getTraceId(), r.getRequestedBy(), r.getRequestedAt().toString(),
                r.getDurationMs(), r.getAiSteps(), r.getRuleSteps(), r.getRequirementAnalysisId(), steps);
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
