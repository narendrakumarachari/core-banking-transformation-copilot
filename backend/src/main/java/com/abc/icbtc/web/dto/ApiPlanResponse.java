package com.abc.icbtc.web.dto;

import java.time.Instant;

/** One REST endpoint design from the API Modernization Agent, as returned by the API. */
public record ApiPlanResponse(
        Long id,
        String applicationName,
        String legacyInterface,
        String httpMethod,
        String restPath,
        String description,
        String openApiSpec,
        String controllerTemplate,
        String dtoTemplate,
        String serviceInterfaceTemplate,
        String backwardCompatNotes,
        String versioningNotes,
        String status,
        String reviewedBy,
        Instant reviewedAt,
        String reviewReason,
        Instant createdAt,
        int approvalsReceived,
        int approvalsRequired) {
}
