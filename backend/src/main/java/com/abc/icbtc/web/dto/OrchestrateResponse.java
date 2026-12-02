package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/** Response for POST /api/v1/orchestrate (201). */
public record OrchestrateResponse(
        Long requestId,
        String intent,
        List<AgentInvocationResult> agentsInvoked,
        String combinedSummary,
        String traceId,
        List<String> errors,
        String requestedBy,
        Instant requestedAt) {
}
