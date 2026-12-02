package com.abc.icbtc.web.dto;

import java.time.Instant;

/** One audit history row. */
public record AuditEventResponse(
        Long id,
        String username,
        String action,
        String details,
        Instant createdAt) {
}
