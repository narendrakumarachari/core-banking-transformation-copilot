package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/** One entry in the unified pending-approval queue. */
public record PendingApprovalResponse(
        String targetType,
        Long targetId,
        String applicationName,
        String title,
        String status,
        Instant createdAt,
        int approvalsReceived,
        int approvalsRequired,
        List<String> decidedBy) {
}
