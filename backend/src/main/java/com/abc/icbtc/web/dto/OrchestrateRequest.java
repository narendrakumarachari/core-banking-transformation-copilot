package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Inbound payload for POST /api/v1/orchestrate. */
public record OrchestrateRequest(
        @NotBlank(message = "request must not be blank")
        @Size(max = 4000, message = "request must be at most 4000 characters")
        String request,
        @Size(max = 120, message = "applicationName must be at most 120 characters")
        String applicationName,
        @Size(max = 500, message = "topic must be at most 500 characters")
        String topic) {
}
