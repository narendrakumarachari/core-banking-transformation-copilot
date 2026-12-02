package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/** A persisted schema comparison (M8). */
public record SchemaComparisonResponse(
        Long id,
        String legacyName,
        String modernName,
        Instant comparedAt,
        List<FieldComparisonDto> fieldComparisons,
        List<String> missingFields,
        List<IncompatibleTypeDto> incompatibleTypes,
        List<String> mandatoryFieldsMissing,
        List<String> duplicateCandidates,
        List<String> dataQualityIssues,
        String summary) {
}
