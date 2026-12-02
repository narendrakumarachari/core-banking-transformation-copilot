package com.abc.icbtc.web.dto;

/** One per-risk record, as returned by the API. */
public record RiskItemResponse(
        Long id,
        Long assessmentId,
        String riskId,
        String category,
        String description,
        String severity,
        String probability,
        String businessImpact,
        String evidence,
        String mitigation,
        String owner,
        String status) {
}
