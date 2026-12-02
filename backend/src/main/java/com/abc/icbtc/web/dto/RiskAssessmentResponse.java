package com.abc.icbtc.web.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/** One risk assessment, as returned by the API. */
public record RiskAssessmentResponse(
        Long id,
        String applicationName,
        int score,
        String level,
        JsonNode factors,
        JsonNode mitigations,
        String assessedBy,
        Instant assessedAt) {
}
