package com.abc.icbtc.service;

/**
 * Result of re-computing the audit hash chain.
 *
 * @param intact        true when every chained row and the chain head agree
 * @param chainedRows   rows covered by the chain
 * @param legacyRows    rows written before the chain existed (not covered)
 * @param firstBrokenId id of the first row whose hash or link does not match, or null
 * @param headMatches   true when the chain head points at the newest chained row
 * @param message       one-line explanation for the UI
 */
public record AuditChainVerification(boolean intact, long chainedRows, long legacyRows,
        Long firstBrokenId, boolean headMatches, String message) {
}
