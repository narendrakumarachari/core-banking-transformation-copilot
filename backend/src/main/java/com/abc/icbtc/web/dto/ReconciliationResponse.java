package com.abc.icbtc.web.dto;

import java.math.BigDecimal;
import java.util.List;

/** Transaction reconciliation report. */
public record ReconciliationResponse(
        int accountsChecked,
        int discrepancyCount,
        BigDecimal totalDiscrepancy,
        List<Discrepancy> discrepancies,
        String note) {

    /** One account whose balance does not equal its signed transaction sum. */
    public record Discrepancy(
            Long accountId,
            String accountNumber,
            BigDecimal balance,
            BigDecimal transactionSum,
            BigDecimal difference) {
    }
}
