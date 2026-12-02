package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Inbound payload for a KYC workflow transition. */
public record KycRequest(
        @NotBlank(message = "KYC status is required") String status) {
}
