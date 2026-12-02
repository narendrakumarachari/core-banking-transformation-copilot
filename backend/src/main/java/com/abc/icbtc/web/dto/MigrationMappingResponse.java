package com.abc.icbtc.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** One field mapping proposed by the Data Migration Agent, as returned by the API. */
public record MigrationMappingResponse(
        Long id,
        String applicationName,
        String sourceField,
        String targetEntity,
        String targetField,
        String transformation,
        BigDecimal confidence,
        String sourceType,
        String targetType,
        String aiExplanation,
        String validationStatus,
        String status,
        String reviewedBy,
        Instant reviewedAt,
        String reviewReason,
        Instant createdAt,
        int approvalsReceived,
        int approvalsRequired) {
}
