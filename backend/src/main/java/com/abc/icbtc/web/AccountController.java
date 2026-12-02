package com.abc.icbtc.web;

import com.abc.icbtc.service.AccountService;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.TransactionService;
import com.abc.icbtc.web.dto.AccountResponse;
import com.abc.icbtc.web.dto.CreateAccountRequest;
import com.abc.icbtc.web.dto.CreateTransactionRequest;
import com.abc.icbtc.web.dto.InterestRequest;
import com.abc.icbtc.web.dto.TransactionResponse;
import jakarta.validation.Valid;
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

/** Account and account-transaction endpoints. */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;
    private final TransactionService transactionService;
    private final AuditService auditService;

    public AccountController(AccountService accountService, TransactionService transactionService,
                             AuditService auditService) {
        this.accountService = accountService;
        this.transactionService = transactionService;
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<Page<AccountResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(accountService.list(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(accountService.get(id));
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(
            @Valid @RequestBody CreateAccountRequest request) {
        AccountResponse created = accountService.create(request);
        auditService.record(currentUsername(), "ACCOUNT_CREATE",
                "Created account " + created.accountNumber() + " for customer "
                        + created.customerId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}/transactions")
    public ResponseEntity<Page<TransactionResponse>> transactions(
            @PathVariable Long id,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(transactionService.listByAccount(id, pageable));
    }

    @PostMapping("/{id}/transactions")
    public ResponseEntity<TransactionResponse> postTransaction(
            @PathVariable Long id,
            @Valid @RequestBody CreateTransactionRequest request) {
        TransactionResponse created = transactionService.post(id, request);
        auditService.record(currentUsername(), "TRANSACTION_POST",
                "Posted " + created.type() + " of " + created.amount() + " "
                        + created.currency() + " on account " + created.accountNumber()
                        + " (" + created.transactionRef() + ")");
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Posts simple interest for a period; returns the new balance. */
    @PostMapping("/{id}/interest")
    public ResponseEntity<AccountResponse> postInterest(
            @PathVariable Long id,
            @Valid @RequestBody InterestRequest request) {
        AccountResponse updated = transactionService.postInterest(
                id, request.annualRatePct(), request.days());
        auditService.record(currentUsername(), "TRANSACTION_POST",
                "Posted INTEREST at " + request.annualRatePct() + "% for " + request.days()
                        + " days on account " + updated.accountNumber()
                        + "; balance now " + updated.balance());
        return ResponseEntity.ok(updated);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
