package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A bank account belonging to a {@link Customer}. Balances are stored in the
 * account currency; the demo data uses USD throughout. Balance changes go
 * through {@link com.abc.icbtc.service.TransactionService} so every change
 * leaves a {@link Transaction} record.
 */
@Entity
@Table(name = "accounts")
public class Account {

    public enum AccountType {
        SAVINGS, CURRENT, FIXED_DEPOSIT, LOAN
    }

    public enum AccountStatus {
        ACTIVE, DORMANT, CLOSED, FROZEN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_number", nullable = false, unique = true, length = 20)
    private String accountNumber;

    // EAGER: every Account DTO needs the owner's name, and the app runs with
    // open-in-view disabled, so a lazy proxy would fail outside a session.
    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountType type;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    /**
     * Funds available to spend: ledger balance minus holds. This tier has
     * no hold mechanism, so holds are zero and availableBalance always
     * equals balance; the field exists so holds can be introduced without
     * changing the API.
     */
    @Column(name = "available_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableBalance = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt = Instant.now();

    protected Account() {
        // JPA
    }

    public Account(String accountNumber, Customer customer, AccountType type,
                   String currency, BigDecimal balance) {
        this.accountNumber = accountNumber;
        this.customer = customer;
        this.type = type;
        this.currency = currency;
        this.balance = balance;
        this.availableBalance = balance;
    }

    public Long getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public Customer getCustomer() {
        return customer;
    }

    public AccountType getType() {
        return type;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    public void setAvailableBalance(BigDecimal availableBalance) {
        this.availableBalance = availableBalance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }
}
