package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.Size;

/**
 * Inbound payload for running the Readiness Agent. The application name
 * is optional: when it is absent or blank the agent assesses ALL
 * applications in the inventory.
 */
public record RunReadinessRequest(
        @Size(max = 120, message = "applicationName must be at most 120 characters")
        String applicationName) {
}
