package com.abc.icbtc.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** One account, as returned by the API. */
public record AccountResponse(
        Long id,
        String accountNumber,
        Long customerId,
        String customerName,
        String type,
        String currency,
        BigDecimal balance,
        BigDecimal availableBalance,
        String status,
        Instant openedAt) {
}
