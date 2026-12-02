package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.time.LocalDate;

/** One customer, as returned by the API. */
public record CustomerResponse(
        Long id,
        String customerNumber,
        String firstName,
        String lastName,
        String fullName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String address,
        String type,
        String status,
        String kycStatus,
        Instant createdAt) {
}
