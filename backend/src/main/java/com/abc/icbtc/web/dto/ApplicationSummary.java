package com.abc.icbtc.web.dto;

/** One row of the legacy application inventory. */
public record ApplicationSummary(
        Long id,
        String name,
        String domain,
        String status,
        String riskLevel,
        String modernizationStrategy) {
}
