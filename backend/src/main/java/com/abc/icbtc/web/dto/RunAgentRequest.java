package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Inbound payload for running an agent against an application.
 * {@code sourceCode} / {@code fileName} are optional and only used by the
 * legacy-analysis run: when sourceCode is present the
 * agent analyses that code ad-hoc instead of the seeded samples.
 */
public record RunAgentRequest(
        @NotBlank(message = "applicationName must not be blank")
        @Size(max = 120, message = "applicationName must be at most 120 characters")
        String applicationName,
        @Size(max = 50000, message = "sourceCode must be at most 50000 characters")
        String sourceCode,
        @Size(max = 200, message = "fileName must be at most 200 characters")
        String fileName) {

    /** Convenience constructor for the common case (no ad-hoc code). */
    public RunAgentRequest(String applicationName) {
        this(applicationName, null, null);
    }
}
