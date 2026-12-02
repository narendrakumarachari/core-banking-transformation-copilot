package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/** One persisted agent run, as returned by the API. */
public record AgentRunResponse(
        Long id,
        String agentType,
        String targetType,
        Long targetId,
        String targetName,
        String status,
        String summary,
        JsonNode findings,
        String requestedBy,
        Instant startedAt,
        Instant completedAt) {
}
