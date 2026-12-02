package com.abc.icbtc.web.dto;

import java.time.Instant;

/** One approval delegation, as returned by the API. */
public record DelegationResponse(
        Long id,
        String delegator,
        String delegate,
        String targetType,
        boolean active,
        Instant expiresAt,
        Instant createdAt) {
}
