package com.abc.icbtc.service.ai;

import com.abc.icbtc.service.KnowledgeAssistantService;
import com.abc.icbtc.service.RetrievalService;
import com.abc.icbtc.service.llm.LlmProvider;
import com.abc.icbtc.service.llm.RetrievedChunk;
import com.abc.icbtc.web.dto.AskResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * AI evaluation harness(SR 11-7 style model validation). Runs a
 * versioned golden set ({@code eval/golden-set.json}) through the live code
 * paths and reports:
 * <ul>
 *   <li>retrieval hit@3 - the expected document is in the top 3 chunks;</li>
 *   <li>answer accuracy - every expected fact appears in the answer;</li>
 *   <li>faithfulness - mean grounding score of the answers;</li>
 *   <li>refusal accuracy - out-of-scope questions get no sourced answer;</li>
 *   <li>requirement system recall and regulation recall;</li>
 *   <li>mapping-inference accuracy against expected target fields.</li>
 * </ul>
 * Thresholds make it a regression gate: {@code EvaluationRegressionTest}
 * fails the build if a prompt, model or retrieval change drops a metric.
 * Running it against a paid LLM costs tokens, so the API requires an explicit
 * {@code confirmLlmCost=true} when the provider is not the offline mock.
 */
@Service
public class EvaluationService {

    public static final Map<String, Double> THRESHOLDS = Map.of(
            "retrievalHitAt3", 0.85, "answerAccuracy", 0.60, "faithfulness", 0.80, "refusalAccuracy", 1.0,
            "requirementSystemRecall", 0.80, "regulationRecall", 0.80, "mappingAccuracy", 0.85);

    private final RetrievalService retrieval;
    private final KnowledgeAssistantService assistant;
    private final RequirementAnalysisService requirements;
    private final MappingInferenceService mappingInference;
    private final LlmProvider llmProvider;
    private final ObjectMapper objectMapper;
    private final Deque<Map<String, Object>> history = new ConcurrentLinkedDeque<>();

    public EvaluationService(RetrievalService retrieval, KnowledgeAssistantService assistant,
                             RequirementAnalysisService requirements, MappingInferenceService mappingInference,
                             LlmProvider llmProvider, ObjectMapper objectMapper) {
        this.retrieval = retrieval;
        this.assistant = assistant;
        this.requirements = requirements;
        this.mappingInference = mappingInference;
        this.llmProvider = llmProvider;
        this.objectMapper = objectMapper;
    }

    public boolean usesPaidModel() {
        return !"mock".equals(llmProvider.providerId());
    }

    public List<Map<String, Object>> history() {
        return List.copyOf(history);
    }

    public Map<String, Object> run(String username) {
        JsonNode golden = load();
        List<Map<String, Object>> details = new ArrayList<>();

        int retrievalHits = 0;
        int answerable = 0;
        int accurate = 0;
        int refusals = 0;
        int refusalCorrect = 0;
        double faithfulnessSum = 0;
        int faithfulnessN = 0;
        for (JsonNode q : golden.get("questions")) {
            String question = q.get("question").asText();
            String expectedDoc = q.get("expectedDocument").isNull() ? null : q.get("expectedDocument").asText();
            List<RetrievedChunk> chunks = retrieval.retrieve(question);
            AskResponse answer = assistant.ask(question);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", q.get("id").asText());
            row.put("question", question);
            if (expectedDoc == null) {
                refusals++;
                boolean ok = answer.citations().isEmpty();
                refusalCorrect += ok ? 1 : 0;
                row.put("refusedCorrectly", ok);
            } else {
                answerable++;
                boolean hit = chunks.stream().limit(3).anyMatch(c -> c.documentTitle().startsWith(expectedDoc));
                retrievalHits += hit ? 1 : 0;
                String text = answer.answer().toLowerCase(Locale.ROOT);
                boolean allFacts = true;
                for (JsonNode f : q.get("expectedFacts")) {
                    allFacts &= text.contains(f.asText().toLowerCase(Locale.ROOT));
                }
                accurate += allFacts ? 1 : 0;
                if (answer.grounding() != null) {
                    faithfulnessSum += answer.grounding().faithfulness();
                    faithfulnessN++;
                }
                row.put("retrievalHitAt3", hit);
                row.put("factsFound", allFacts);
                row.put("faithfulness", answer.grounding() == null ? null : answer.grounding().faithfulness());
            }
            details.add(row);
        }

        int expectedSystems = 0;
        int foundSystems = 0;
        int expectedRegs = 0;
        int foundRegs = 0;
        for (JsonNode r : golden.get("requirements")) {
            RequirementAnalysisService.Impact impact = requirements.computeImpact(r.get("text").asText());
            List<String> systems = impact.affectedSystems().stream()
                    .map(RequirementAnalysisService.AffectedSystem::name).toList();
            List<String> regs = impact.regulations().stream().map(RequirementAnalysisService.RegulatoryItem::id)
                    .toList();
            List<String> missingSystems = new ArrayList<>();
            for (JsonNode s : r.get("expectedSystems")) {
                expectedSystems++;
                if (systems.contains(s.asText())) {
                    foundSystems++;
                } else {
                    missingSystems.add(s.asText());
                }
            }
            for (JsonNode g : r.get("expectedRegulations")) {
                expectedRegs++;
                foundRegs += regs.contains(g.asText()) ? 1 : 0;
            }
            details.add(Map.of("id", r.get("id").asText(), "systemsFound", systems, "missingSystems", missingSystems,
                    "regulationsFound", regs, "generatedBy", impact.provenance().generatedBy()));
        }

        List<MappingInferenceService.SourceField> fields = new ArrayList<>();
        Map<String, String> expected = new LinkedHashMap<>();
        for (JsonNode m : golden.get("mappings")) {
            fields.add(new MappingInferenceService.SourceField(m.get("field").asText(), m.get("type").asText(), true,
                    m.get("sample").asText()));
            expected.put(m.get("field").asText(), m.get("expected").asText());
        }
        MappingInferenceService.Inference inference = mappingInference.infer("LEGACY_CUSTOMER", fields, null, false,
                username);
        int mappingCorrect = 0;
        for (MappingInferenceService.Proposal p : inference.proposals()) {
            if ((p.targetEntity() + "." + p.targetField()).equals(expected.get(p.sourceField()))) {
                mappingCorrect++;
            }
        }

        Map<String, Double> metrics = new LinkedHashMap<>();
        metrics.put("retrievalHitAt3", ratio(retrievalHits, answerable));
        metrics.put("answerAccuracy", ratio(accurate, answerable));
        metrics.put("faithfulness", faithfulnessN == 0 ? 1.0 : Math.round(faithfulnessSum / faithfulnessN * 100) / 100.0);
        metrics.put("refusalAccuracy", ratio(refusalCorrect, refusals));
        metrics.put("requirementSystemRecall", ratio(foundSystems, expectedSystems));
        metrics.put("regulationRecall", ratio(foundRegs, expectedRegs));
        metrics.put("mappingAccuracy", ratio(mappingCorrect, expected.size()));
        Map<String, Boolean> passed = new LinkedHashMap<>();
        metrics.forEach((k, v) -> passed.put(k, v >= THRESHOLDS.getOrDefault(k, 0.0)));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("goldenSet", golden.get("version").asText());
        result.put("provider", llmProvider.providerId());
        result.put("model", llmProvider.model());
        result.put("runAt", Instant.now().toString());
        result.put("runBy", username);
        result.put("metrics", metrics);
        result.put("thresholds", THRESHOLDS);
        result.put("passed", passed);
        result.put("allPassed", passed.values().stream().allMatch(Boolean::booleanValue));
        result.put("details", details);
        history.addFirst(result);
        while (history.size() > 10) {
            history.removeLast();
        }
        return result;
    }

    private static double ratio(int a, int b) {
        return b == 0 ? 1.0 : Math.round((double) a / b * 100.0) / 100.0;
    }

    private JsonNode load() {
        try {
            return objectMapper.readTree(new ClassPathResource("eval/golden-set.json").getInputStream());
        } catch (IOException ex) {
            throw new IllegalStateException("Golden set missing", ex);
        }
    }
}
