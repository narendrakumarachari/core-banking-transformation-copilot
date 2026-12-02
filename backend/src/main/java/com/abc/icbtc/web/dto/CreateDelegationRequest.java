package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Inbound payload for creating an approval delegation. */
public record CreateDelegationRequest(
        @NotBlank(message = "Delegator is required")
        @Size(max = 160, message = "Delegator must be at most 160 characters")
        String delegator,

        @NotBlank(message = "Delegate is required")
        @Size(max = 160, message = "Delegate must be at most 160 characters")
        String delegate,

        /** Item type covered, or null/blank for all types. */
        @Size(max = 30, message = "Target type must be at most 30 characters")
        String targetType,

        /** Optional expiry; must be in the future when supplied. */
        Instant expiresAt) {
}
