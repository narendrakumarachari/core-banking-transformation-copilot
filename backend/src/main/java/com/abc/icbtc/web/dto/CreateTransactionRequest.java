package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Inbound payload for posting a transaction to an account. */
public record CreateTransactionRequest(
        @NotBlank String type,
        @NotNull @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        BigDecimal amount,
        String description,
        String relatedAccountNumber) {
}
