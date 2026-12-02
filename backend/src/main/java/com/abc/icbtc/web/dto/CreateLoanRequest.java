package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Inbound payload for creating a loan for an existing customer. */
public record CreateLoanRequest(
        @NotNull Long customerId,
        Long accountId,
        @NotBlank String type,
        @NotNull @DecimalMin(value = "0.01", message = "Principal must be greater than zero")
        BigDecimal principalAmount,
        @NotNull @DecimalMin(value = "0.00", message = "Interest rate must not be negative")
        BigDecimal interestRateAnnualPct,
        @Min(value = 1, message = "Term must be at least 1 month") int termMonths) {
}
