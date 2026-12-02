package com.abc.icbtc.service.agents;

import java.util.List;
import java.util.Map;

/**
 * The structured result of a legacy code analysis. Every field is derived
 * deterministically from the code samples by documented heuristics in
 * {@link LegacyCodeAnalysisAgent} — no LLM is involved, so the result is
 * fully explainable and reproducible.
 */
public record AnalysisResult(
        List<String> languages,
        int totalLines,
        int sampleCount,
        List<String> patterns,
        List<String> businessRules,
        List<String> dependencies,
        int complexityScore,
        String complexityExplanation,
        List<String> riskFlags,
        boolean hasSamples,
        /** Dependency graph: {"nodes": [{"id", "label", "type"}], "edges": [{"from", "to"}]}. */
        Map<String, Object> dependencyGraph,
        /** File/line evidence: [{"file", "line", "excerpt"}]. */
        List<Map<String, String>> evidence) {
}
