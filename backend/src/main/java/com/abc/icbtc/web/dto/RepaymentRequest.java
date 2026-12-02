package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Inbound payload for a loan repayment. */
public record RepaymentRequest(
        @NotNull @DecimalMin(value = "0.01", message = "Repayment amount must be greater than zero")
        BigDecimal amount) {
}
