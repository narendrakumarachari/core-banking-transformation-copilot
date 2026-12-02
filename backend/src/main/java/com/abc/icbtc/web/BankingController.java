package com.abc.icbtc.web;

import com.abc.icbtc.service.BankingSummaryService;
import com.abc.icbtc.web.dto.BankingSummary;
import com.abc.icbtc.web.dto.ReconciliationResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Real banking-domain aggregates (counts and sums over live data). */
@RestController
@RequestMapping("/api/v1/banking")
public class BankingController {

    private final BankingSummaryService bankingSummaryService;

    public BankingController(BankingSummaryService bankingSummaryService) {
        this.bankingSummaryService = bankingSummaryService;
    }

    @GetMapping("/summary")
    public ResponseEntity<BankingSummary> summary() {
        return ResponseEntity.ok(bankingSummaryService.getSummary());
    }

    /** Transaction reconciliation: balances vs signed transaction sums. */
    @GetMapping("/reconciliation")
    public ResponseEntity<ReconciliationResponse> reconciliation() {
        return ResponseEntity.ok(bankingSummaryService.reconcile());
    }
}
