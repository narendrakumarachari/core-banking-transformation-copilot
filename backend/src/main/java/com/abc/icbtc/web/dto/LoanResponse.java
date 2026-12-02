package com.abc.icbtc.web.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** One loan, as returned by the API. */
public record LoanResponse(
        Long id,
        String loanNumber,
        Long customerId,
        String customerName,
        Long accountId,
        String accountNumber,
        String type,
        BigDecimal principalAmount,
        BigDecimal interestRateAnnualPct,
        int termMonths,
        BigDecimal outstandingBalance,
        BigDecimal emi,
        String repaymentStatus,
        String status,
        Instant disbursedAt) {
}
