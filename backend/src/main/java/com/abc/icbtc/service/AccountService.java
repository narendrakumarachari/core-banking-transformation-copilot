package com.abc.icbtc.service;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.Customer;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.web.dto.AccountResponse;
import com.abc.icbtc.web.dto.CreateAccountRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Account read/write operations. */
@Service
public class AccountService {

    private final AccountRepository accounts;
    private final CustomerService customerService;

    public AccountService(AccountRepository accounts, CustomerService customerService) {
        this.accounts = accounts;
        this.customerService = customerService;
    }

    public Page<AccountResponse> list(Pageable pageable) {
        return accounts.findAll(pageable).map(AccountService::toResponse);
    }

    public List<AccountResponse> listByCustomer(Long customerId) {
        customerService.findById(customerId);
        return accounts.findByCustomerId(customerId).stream()
                .map(AccountService::toResponse).toList();
    }

    public AccountResponse get(Long id) {
        return toResponse(findById(id));
    }

    public Account findById(Long id) {
        return accounts.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Account not found: " + id));
    }

    @Transactional
    public AccountResponse create(CreateAccountRequest request) {
        Customer customer = customerService.findById(request.customerId());
        Account.AccountType type = parseType(request.type());
        String prefix = switch (type) {
            case SAVINGS -> "SAV";
            case CURRENT -> "CUR";
            case FIXED_DEPOSIT -> "FD";
            case LOAN -> "LN";
        };
        String number = prefix + "-" + (100000 + accounts.count() + 1);
        BigDecimal opening = request.openingBalance() == null
                ? BigDecimal.ZERO : request.openingBalance();
        Account account = new Account(number, customer, type, "USD", opening);
        return toResponse(accounts.save(account));
    }

    private Account.AccountType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Account type is required");
        }
        try {
            return Account.AccountType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown account type: " + raw);
        }
    }

    public static AccountResponse toResponse(Account a) {
        return new AccountResponse(a.getId(), a.getAccountNumber(), a.getCustomer().getId(),
                a.getCustomer().getFullName(), a.getType().name(), a.getCurrency(),
                a.getBalance(), a.getAvailableBalance(), a.getStatus().name(), a.getOpenedAt());
    }
}
