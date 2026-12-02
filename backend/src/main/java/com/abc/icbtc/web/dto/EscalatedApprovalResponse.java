package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * One pending item that has waited longer than the escalation threshold
 * {@code escalated} is always true here; it is included so
 * clients can treat escalated rows uniformly.
 */
public record EscalatedApprovalResponse(
        String targetType,
        Long targetId,
        String applicationName,
        String title,
        String status,
        Instant createdAt,
        long ageDays,
        boolean escalated,
        int approvalsReceived,
        int approvalsRequired,
        List<String> decidedBy) {
}
