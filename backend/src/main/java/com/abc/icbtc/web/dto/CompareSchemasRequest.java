package com.abc.icbtc.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Inbound payload for POST /api/v1/schemas/compare. */
public record CompareSchemasRequest(
        @NotNull @Valid SchemaDto legacySchema,
        @NotNull @Valid SchemaDto modernSchema) {
}
