package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Inbound payload for requesting clarification on a migration mapping. */
public record ClarificationRequest(
        @NotBlank(message = "A clarification reason is required")
        @Size(max = 500, message = "Reason must be at most 500 characters")
        String reason) {
}
