package com.abc.icbtc.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** One transaction, as returned by the API. */
public record TransactionResponse(
        Long id,
        String transactionRef,
        Long accountId,
        String accountNumber,
        String type,
        BigDecimal amount,
        String currency,
        String description,
        String status,
        String relatedAccountNumber,
        String debitAccountNumber,
        String creditAccountNumber,
        Instant createdAt) {
}
