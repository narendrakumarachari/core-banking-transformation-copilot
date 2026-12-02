package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * One business analysis, as returned by the API. Workflow steps, lifecycle
 * states and business rules are JSON arrays of
 * {text, label, chunkId, documentId, documentTitle, source}; gaps are a
 * JSON array of {text, label}. Every item carries its label: DOCUMENTED
 * for statements cited to a source document, ASSUMED for coverage gaps
 * the documents do not cover.
 */
public record BusinessAnalysisResponse(
        Long id,
        String applicationName,
        String topic,
        String summary,
        JsonNode workflowSteps,
        JsonNode lifecycleStates,
        JsonNode businessRules,
        JsonNode gaps,
        double confidence,
        String analysedBy,
        Instant analysedAt) {
}
