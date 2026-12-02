package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Inbound payload for running the Business Analysis Agent. */
public record RunBusinessAnalysisRequest(
        @NotBlank(message = "applicationName must not be blank")
        @Size(max = 120, message = "applicationName must be at most 120 characters")
        String applicationName,
        @NotBlank(message = "topic must not be blank")
        @Size(max = 500, message = "topic must be at most 500 characters")
        String topic) {
}
