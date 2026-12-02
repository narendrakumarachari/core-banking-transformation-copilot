package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;

/** One readiness assessment, as returned by the API. */
public record ReadinessAssessmentResponse(
        Long id,
        String applicationName,
        int score,
        JsonNode dimensions,
        String assessedBy,
        Instant assessedAt,
        List<ChecklistItem> checklist,
        List<String> openRisks,
        List<String> requiredApprovals,
        List<String> nextActions,
        String goLiveRecommendation,
        String disclaimer) {
}
