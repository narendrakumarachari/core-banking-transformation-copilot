package com.abc.icbtc.web;

import com.abc.icbtc.service.ApprovalService;
import com.abc.icbtc.service.ai.AiReasoner;
import com.abc.icbtc.service.ai.AiUsageMetrics;
import com.abc.icbtc.service.ai.BusinessRuleExtractionService;
import com.abc.icbtc.service.ai.CopilotService;
import com.abc.icbtc.service.ai.MappingInferenceService;
import com.abc.icbtc.service.ai.RegulatoryCatalog;
import com.abc.icbtc.service.ai.RequirementAnalysisService;
import com.abc.icbtc.service.ai.RequirementApprovalService;
import com.abc.icbtc.service.ai.RiskInsightService;
import com.abc.icbtc.service.ai.TestGenerationService;
import com.abc.icbtc.service.llm.GeminiLlmProvider;
import com.abc.icbtc.service.llm.LlmProvider;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for the AI capabilities added in the requirement
 * impact analysis, the copilot flow, mapping inference, test generation, risk
 * insight, regulatory checks, business-rule extraction and AI usage/status.
 * Role rules are in {@code SecurityConfig}.
 */
@RestController
public class AiFeaturesController {

    private final RequirementAnalysisService requirements;
    private final RequirementApprovalService requirementApprovals;
    private final CopilotService copilot;
    private final MappingInferenceService mappingInference;
    private final TestGenerationService testGeneration;
    private final RiskInsightService riskInsight;
    private final BusinessRuleExtractionService ruleExtraction;
    private final AiUsageMetrics usage;
    private final AiReasoner reasoner;
    private final LlmProvider llmProvider;

    public AiFeaturesController(RequirementAnalysisService requirements,
                                RequirementApprovalService requirementApprovals, CopilotService copilot,
                                MappingInferenceService mappingInference, TestGenerationService testGeneration,
                                RiskInsightService riskInsight, BusinessRuleExtractionService ruleExtraction,
                                AiUsageMetrics usage, AiReasoner reasoner, LlmProvider llmProvider) {
        this.requirements = requirements;
        this.requirementApprovals = requirementApprovals;
        this.copilot = copilot;
        this.mappingInference = mappingInference;
        this.testGeneration = testGeneration;
        this.riskInsight = riskInsight;
        this.ruleExtraction = ruleExtraction;
        this.usage = usage;
        this.reasoner = reasoner;
        this.llmProvider = llmProvider;
    }

    public record RequirementRequest(String title, String text) {
    }

    public record DecisionRequest(String decision, String reason) {
    }

    public record InferRequest(String table, String applicationName, Boolean persist,
                               List<MappingInferenceService.SourceField> fields) {
    }

    public record GenerateTestsRequest(String requirementRef, String text, String application, Boolean persist) {
    }

    public record TextRequest(String text) {
    }

    // ---- requirements

    @PostMapping("/api/v1/requirements/analyze")
    public ResponseEntity<RequirementAnalysisService.AnalysisView> analyze(@RequestBody RequirementRequest req) {
        return ResponseEntity.ok(requirements.analyze(req.title(), req.text(), user()));
    }

    @GetMapping("/api/v1/requirements")
    public List<RequirementAnalysisService.AnalysisView> listRequirements() {
        return requirements.recent();
    }

    @GetMapping("/api/v1/requirements/{id}")
    public RequirementAnalysisService.AnalysisView getRequirement(@PathVariable Long id) {
        return requirements.get(id);
    }

    @PostMapping("/api/v1/requirements/{id}/decision")
    public ApprovalService.DecisionOutcome decideRequirement(@PathVariable Long id, @RequestBody DecisionRequest req) {
        return requirementApprovals.decide(id, user(), req.decision(), req.reason());
    }

    // ---- copilot

    @PostMapping("/api/v1/copilot/run")
    public CopilotService.RunView runCopilot(@RequestBody RequirementRequest req) {
        return copilot.run(req.title(), req.text(), user());
    }

    @GetMapping("/api/v1/copilot/runs")
    public List<CopilotService.RunView> copilotRuns() {
        return copilot.recent();
    }

    @GetMapping("/api/v1/copilot/runs/{id}")
    public CopilotService.RunView copilotRun(@PathVariable Long id) {
        return copilot.get(id);
    }

    // ---- mapping inference / tests / risk

    @PostMapping("/api/v1/migration/infer")
    public MappingInferenceService.Inference infer(@RequestBody InferRequest req) {
        return mappingInference.infer(req.table(), req.fields(), req.applicationName(),
                Boolean.TRUE.equals(req.persist()), user());
    }

    @PostMapping("/api/v1/testing/generate")
    public TestGenerationService.Generation generateTests(@RequestBody GenerateTestsRequest req) {
        return testGeneration.generate(req.requirementRef(), req.text(), req.application(),
                Boolean.TRUE.equals(req.persist()), user());
    }

    @GetMapping("/api/v1/risks/insight/{application}")
    public RiskInsightService.Insight riskInsight(@PathVariable String application) {
        return riskInsight.insight(application);
    }

    // ---- integration contract diff

    private com.abc.icbtc.service.ai.ContractDiffService contractDiff;

    @org.springframework.beans.factory.annotation.Autowired
    void setContractDiff(com.abc.icbtc.service.ai.ContractDiffService contractDiff) {
        this.contractDiff = contractDiff;
    }

    public record ContractDiffRequest(List<com.abc.icbtc.service.ai.ContractDiffService.Field> legacy,
                                      List<com.abc.icbtc.service.ai.ContractDiffService.Field> modern) {
    }

    @PostMapping("/api/v1/integration/contract-diff")
    public com.abc.icbtc.service.ai.ContractDiffService.Diff contractDiff(@RequestBody ContractDiffRequest req) {
        if (req.legacy() == null || req.modern() == null) {
            throw new IllegalArgumentException("Both legacy and modern field lists are required");
        }
        return contractDiff.diff(req.legacy(), req.modern());
    }

    // ---- regulatory

    @GetMapping("/api/v1/regulatory/catalog")
    public Map<String, Object> regulatoryCatalog() {
        return Map.of("disclaimer", RegulatoryCatalog.DISCLAIMER, "regulations", RegulatoryCatalog.ALL);
    }

    @PostMapping("/api/v1/regulatory/check")
    public Map<String, Object> regulatoryCheck(@RequestBody TextRequest req) {
        return Map.of("disclaimer", RegulatoryCatalog.DISCLAIMER,
                "regulations", RegulatoryCatalog.triggeredBy(req.text()));
    }

    // ---- knowledge rules

    @GetMapping("/api/v1/knowledge/documents/{id}/rules")
    public BusinessRuleExtractionService.Extraction extractRules(@PathVariable Long id) {
        return ruleExtraction.extract(id);
    }

    // ---- AI status / usage

    @GetMapping("/api/v1/ai/status")
    public Map<String, Object> aiStatus() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("provider", llmProvider.providerId());
        out.put("activeModel", llmProvider.model());
        out.put("modelChain", llmProvider instanceof GeminiLlmProvider g ? g.models() : List.of(llmProvider.model()));
        out.put("aiReasoningAvailable", reasoner.aiAvailable());
        out.put("note", reasoner.aiAvailable()
                ? "Agents use the LLM and fall back to their rule engines on failure; every output is labelled."
                : "No LLM configured: agents use their deterministic rule engines and label output rule-generated.");
        return out;
    }

    @GetMapping("/api/v1/admin/ai-usage")
    public Map<String, Object> aiUsage() {
        return usage.summary();
    }

    // ---- AI evaluation harness (admin)

    private com.abc.icbtc.service.ai.EvaluationService evaluation;

    @org.springframework.beans.factory.annotation.Autowired
    void setEvaluation(com.abc.icbtc.service.ai.EvaluationService evaluation) {
        this.evaluation = evaluation;
    }

    /**
     * Runs the golden set. Against a paid model this costs tokens (about 20
     * LLM calls), so it requires {@code confirmLlmCost=true}; otherwise 409.
     */
    @PostMapping("/api/v1/admin/eval/run")
    public ResponseEntity<Map<String, Object>> runEvaluation(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean confirmLlmCost) {
        if (evaluation.usesPaidModel() && !confirmLlmCost) {
            return ResponseEntity.status(409).body(Map.of("message",
                    "The active provider is " + llmProvider.providerId() + ": running the golden set makes about 20 "
                            + "paid LLM calls. Re-run with confirmLlmCost=true to proceed."));
        }
        return ResponseEntity.ok(evaluation.run(user()));
    }

    @GetMapping("/api/v1/admin/eval/history")
    public List<Map<String, Object>> evaluationHistory() {
        return evaluation.history();
    }

    private static String user() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "anonymous" : auth.getName();
    }
}
