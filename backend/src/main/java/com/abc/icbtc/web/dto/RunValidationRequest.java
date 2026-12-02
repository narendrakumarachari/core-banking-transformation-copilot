package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Inbound payload for POST /api/v1/validations/run. */
public record RunValidationRequest(@NotBlank String applicationName) {
}
