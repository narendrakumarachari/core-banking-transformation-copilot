package com.abc.icbtc.web;

import com.abc.icbtc.service.AccountService;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.CustomerService;
import com.abc.icbtc.web.dto.AccountResponse;
import com.abc.icbtc.web.dto.CreateCustomerRequest;
import com.abc.icbtc.web.dto.CustomerResponse;
import com.abc.icbtc.web.dto.KycRequest;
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

/** Customer endpoints. */
@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService customerService;
    private final AccountService accountService;
    private final AuditService auditService;

    public CustomerController(CustomerService customerService, AccountService accountService,
                              AuditService auditService) {
        this.customerService = customerService;
        this.accountService = accountService;
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<Page<CustomerResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(customerService.list(pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(customerService.get(id));
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> create(
            @Valid @RequestBody CreateCustomerRequest request) {
        CustomerResponse created = customerService.create(request);
        auditService.record(currentUsername(), "CUSTOMER_CREATE",
                "Created customer " + created.customerNumber() + " (" + created.fullName() + ")");
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}/accounts")
    public ResponseEntity<List<AccountResponse>> accounts(@PathVariable Long id) {
        return ResponseEntity.ok(accountService.listByCustomer(id));
    }

    /** KYC workflow transition. */
    @PostMapping("/{id}/kyc")
    public ResponseEntity<CustomerResponse> kyc(
            @PathVariable Long id,
            @Valid @RequestBody KycRequest request) {
        CustomerResponse updated = customerService.updateKyc(id, request.status());
        auditService.record(currentUsername(), "KYC_UPDATE",
                "KYC for customer " + updated.customerNumber() + " → " + updated.kycStatus());
        return ResponseEntity.ok(updated);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
