package com.abc.icbtc.web.dto;

/** One point of the monthly migration-progress series (synthetic demo data). */
public record MigrationProgressPoint(String label, int completedPct) {
}
