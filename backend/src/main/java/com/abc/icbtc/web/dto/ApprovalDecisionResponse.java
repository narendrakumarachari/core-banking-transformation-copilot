package com.abc.icbtc.web.dto;

import java.time.Instant;

/** One recorded human decision on a human-gated item. */
public record ApprovalDecisionResponse(
        Long id,
        String targetType,
        Long targetId,
        String decidedBy,
        String decision,
        String reason,
        Instant decidedAt) {
}
