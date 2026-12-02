package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Inbound payload for creating a customer. */
public record CreateCustomerRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Email @Size(max = 160) String email,
        @Size(max = 30) String phone,
        LocalDate dateOfBirth,
        @Size(max = 255) String address,
        String type) {
}
