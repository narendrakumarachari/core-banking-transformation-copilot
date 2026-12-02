package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Inbound payload for posting interest to an account. */
public record InterestRequest(
        @NotNull @DecimalMin(value = "0.00", message = "Annual rate must not be negative")
        BigDecimal annualRatePct,
        @Min(value = 1, message = "Days must be at least 1") int days) {
}
