package com.abc.icbtc.web;

import com.abc.icbtc.service.LoanService;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.web.dto.CreateLoanRequest;
import com.abc.icbtc.web.dto.LoanResponse;
import com.abc.icbtc.web.dto.RepaymentRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Loan endpoints. */
@RestController
@RequestMapping("/api/v1/loans")
public class LoanController {

    private final LoanService loanService;
    private final AuditService auditService;

    public LoanController(LoanService loanService, AuditService auditService) {
        this.loanService = loanService;
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<Page<LoanResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(loanService.list(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<LoanResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.get(id));
    }

    @PostMapping
    public ResponseEntity<LoanResponse> create(
            @Valid @RequestBody CreateLoanRequest request) {
        LoanResponse created = loanService.create(request);
        auditService.record(currentUsername(), "LOAN_CREATE",
                "Created loan " + created.loanNumber() + " for customer "
                        + created.customerId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Records a repayment against a loan. */
    @PostMapping("/{id}/repayments")
    public ResponseEntity<LoanResponse> repay(
            @PathVariable Long id,
            @Valid @RequestBody RepaymentRequest request) {
        LoanResponse updated = loanService.repay(id, request.amount());
        auditService.record(currentUsername(), "LOAN_REPAYMENT",
                "Repayment of " + request.amount() + " on loan " + updated.loanNumber()
                        + "; outstanding now " + updated.outstandingBalance());
        return ResponseEntity.ok(updated);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
