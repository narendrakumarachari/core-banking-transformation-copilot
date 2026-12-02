package com.abc.icbtc.web.dto;

/**
 * Count of inventoried applications per risk level.
 * Computed live from the application inventory, so the frontend can
 * render the risk-distribution chart instead of per-row chips only.
 */
public record RiskDistribution(int low, int medium, int high) {
}
