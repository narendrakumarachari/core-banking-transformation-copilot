package com.abc.icbtc.web.dto;

/** One legacy↔modern field comparison. */
public record FieldComparisonDto(
        String legacyField,
        String modernField,
        String legacyType,
        String modernType,
        String matchType,
        String note) {
}
