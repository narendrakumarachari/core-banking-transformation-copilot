package com.abc.icbtc.web.dto;

import java.math.BigDecimal;

/** Real aggregates over the seeded / created banking domain data. */
public record BankingSummary(
        long totalCustomers,
        long totalAccounts,
        BigDecimal totalActiveBalances,
        long totalLoans,
        BigDecimal totalActiveLoanOutstanding,
        long totalTransactions) {
}
