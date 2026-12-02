package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Inbound payload for POST /api/v1/migration/code-templates. */
public record GenerateTemplateRequest(@NotBlank String applicationName) {
}
