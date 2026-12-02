package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/** One persisted orchestration run, for the runs list/detail endpoints. */
public record OrchestrationRunResponse(
        Long id,
        String request,
        String intent,
        String applicationName,
        JsonNode agentsInvoked,
        JsonNode errors,
        String combinedSummary,
        String status,
        String traceId,
        String requestedBy,
        Instant requestedAt,
        Instant completedAt) {
}
