package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Inbound payload for opening an account for an existing customer. */
public record CreateAccountRequest(
        @NotNull Long customerId,
        @NotBlank String type,
        @DecimalMin(value = "0.00", message = "Opening balance must not be negative")
        BigDecimal openingBalance) {
}
