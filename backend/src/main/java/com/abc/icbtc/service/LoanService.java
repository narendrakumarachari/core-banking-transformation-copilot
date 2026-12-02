package com.abc.icbtc.service;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.Customer;
import com.abc.icbtc.domain.Loan;
import com.abc.icbtc.repository.LoanRepository;
import com.abc.icbtc.web.dto.AccountResponse;
import com.abc.icbtc.web.dto.CreateLoanRequest;
import com.abc.icbtc.web.dto.LoanResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loan read/write operations. */
@Service
public class LoanService {

    private final LoanRepository loans;
    private final CustomerService customerService;
    private final AccountService accountService;

    public LoanService(LoanRepository loans, CustomerService customerService,
                       AccountService accountService) {
        this.loans = loans;
        this.customerService = customerService;
        this.accountService = accountService;
    }

    public Page<LoanResponse> list(Pageable pageable) {
        return loans.findAll(pageable).map(LoanService::toResponse);
    }

    public List<LoanResponse> listByCustomer(Long customerId) {
        customerService.findById(customerId);
        return loans.findByCustomerId(customerId).stream()
                .map(LoanService::toResponse).toList();
    }

    public LoanResponse get(Long id) {
        return toResponse(loans.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Loan not found: " + id)));
    }

    @Transactional
    public LoanResponse create(CreateLoanRequest request) {
        Customer customer = customerService.findById(request.customerId());
        Account account = request.accountId() == null ? null : accountService.findById(request.accountId());
        Loan.LoanType type = parseType(request.type());
        String number = "LOAN-" + (1000 + loans.count() + 1);
        Loan loan = new Loan(number, customer, account, type, request.principalAmount(),
                request.interestRateAnnualPct(), request.termMonths(),
                request.principalAmount());
        return toResponse(loans.save(loan));
    }

    /**
     * Records a repayment. Transactional: reduces the
     * outstanding balance by the amount; a repayment that would overpay
     * (amount &gt; outstanding) or a repayment on a non-ACTIVE loan is
     * rejected with 400. When the outstanding balance reaches zero the
     * loan is PAID_OFF (status and repayment status together).
     */
    @Transactional
    public LoanResponse repay(Long id, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Repayment amount must be greater than zero");
        }
        Loan loan = loans.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Loan not found: " + id));
        if (loan.getStatus() != Loan.LoanStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "Loan " + loan.getLoanNumber() + " is not active (status: "
                            + loan.getStatus() + ") and cannot accept repayments");
        }
        if (amount.compareTo(loan.getOutstandingBalance()) > 0) {
            throw new IllegalArgumentException(
                    "Repayment of " + amount + " exceeds the outstanding balance of "
                            + loan.getOutstandingBalance() + " for loan " + loan.getLoanNumber());
        }
        BigDecimal remaining = loan.getOutstandingBalance().subtract(amount);
        loan.setOutstandingBalance(remaining);
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            loan.setStatus(Loan.LoanStatus.PAID_OFF);
            loan.setRepaymentStatus(Loan.RepaymentStatus.PAID_OFF);
        }
        return toResponse(loans.save(loan));
    }

    private Loan.LoanType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Loan type is required");
        }
        try {
            return Loan.LoanType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown loan type: " + raw);
        }
    }

    public static LoanResponse toResponse(Loan l) {
        return new LoanResponse(l.getId(), l.getLoanNumber(), l.getCustomer().getId(),
                l.getCustomer().getFullName(),
                l.getAccount() == null ? null : l.getAccount().getId(),
                l.getAccount() == null ? null : l.getAccount().getAccountNumber(),
                l.getType().name(), l.getPrincipalAmount(), l.getInterestRateAnnualPct(),
                l.getTermMonths(), l.getOutstandingBalance(), l.getEmi(),
                l.getRepaymentStatus().name(), l.getStatus().name(),
                l.getDisbursedAt());
    }
}
