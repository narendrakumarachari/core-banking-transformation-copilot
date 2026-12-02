package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;

/** One modernization recommendation, as returned by the API. */
public record RecommendationResponse(
        Long id,
        String applicationName,
        String agentType,
        String strategy,
        String rationale,
        JsonNode evidence,
        String effort,
        BigDecimal confidence,
        java.util.List<String> benefits,
        java.util.List<String> risks,
        java.util.List<String> dependencies,
        String estimateDisclaimer,
        String status,
        String reviewedBy,
        Instant reviewedAt,
        String reviewReason,
        Instant createdAt,
        int approvalsReceived,
        int approvalsRequired) {
}
