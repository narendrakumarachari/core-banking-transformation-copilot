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
 * A single money movement on an {@link Account}. Amounts are always positive;
 * the direction is given by {@link TransactionType}. Synthetic demo data only.
 */
@Entity
@Table(name = "transactions")
public class Transaction {

    public enum TransactionType {
        DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, PAYMENT, INTEREST
    }

    public enum TransactionStatus {
        COMPLETED, PENDING, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_ref", nullable = false, unique = true, length = 30)
    private String transactionRef;

    // EAGER: every Transaction DTO needs the account number, and the app runs
    // with open-in-view disabled, so a lazy proxy would fail outside a session.
    @ManyToOne(optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status = TransactionStatus.COMPLETED;

    @Column(name = "related_account_number", length = 20)
    private String relatedAccountNumber;

    /**
     * Explicit debit/credit account pair. For a debit
     * (WITHDRAWAL, TRANSFER_OUT, PAYMENT) the debit account is this
     * transaction's account and the credit account is the related account
     * (when known). For a credit (DEPOSIT, TRANSFER_IN, INTEREST) it is
     * the other way round. {@link #relatedAccountNumber} is kept for
     * backward compatibility.
     */
    @Column(name = "debit_account_number", length = 20)
    private String debitAccountNumber;

    @Column(name = "credit_account_number", length = 20)
    private String creditAccountNumber;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Transaction() {
        // JPA
    }

    public Transaction(String transactionRef, Account account, TransactionType type,
                       BigDecimal amount, String currency, String description,
                       String relatedAccountNumber) {
        this.transactionRef = transactionRef;
        this.account = account;
        this.type = type;
        this.amount = amount;
        this.currency = currency;
        this.description = description;
        this.relatedAccountNumber = relatedAccountNumber;
        // Explicit debit/credit pair, derived from the direction.
        switch (type) {
            case WITHDRAWAL, TRANSFER_OUT, PAYMENT -> {
                this.debitAccountNumber = account.getAccountNumber();
                this.creditAccountNumber = relatedAccountNumber;
            }
            case DEPOSIT, TRANSFER_IN, INTEREST -> {
                this.debitAccountNumber = relatedAccountNumber;
                this.creditAccountNumber = account.getAccountNumber();
            }
        }
    }

    public Long getId() {
        return id;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public Account getAccount() {
        return account;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public String getRelatedAccountNumber() {
        return relatedAccountNumber;
    }

    public String getDebitAccountNumber() {
        return debitAccountNumber;
    }

    public String getCreditAccountNumber() {
        return creditAccountNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
