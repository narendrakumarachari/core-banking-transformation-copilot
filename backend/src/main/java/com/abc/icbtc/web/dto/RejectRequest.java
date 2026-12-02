package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Inbound payload for rejecting a recommendation. */
public record RejectRequest(
        @NotBlank(message = "A rejection reason is required")
        @Size(max = 500, message = "Reason must be at most 500 characters")
        String reason) {
}
