package com.abc.icbtc.service;

import com.abc.icbtc.common.AccountNumberMasker;
import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.Transaction;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.repository.TransactionRepository;
import com.abc.icbtc.web.dto.AccountResponse;
import com.abc.icbtc.web.dto.CreateTransactionRequest;
import com.abc.icbtc.web.dto.TransactionResponse;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transaction posting. Every balance change happens here, inside one
 * transaction, so the account balance and the transaction record can never
 * drift apart. Withdrawals and payments that exceed the balance are
 * rejected with 400 (insufficient funds).
 */
@Service
public class TransactionService {

    private final TransactionRepository transactions;
    private final AccountRepository accounts;
    private final AccountService accountService;

    public TransactionService(TransactionRepository transactions, AccountRepository accounts,
                              AccountService accountService) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.accountService = accountService;
    }

    public Page<TransactionResponse> listByAccount(Long accountId, Pageable pageable) {
        accountService.findById(accountId);
        return transactions.findByAccountIdOrderByCreatedAtDesc(accountId, pageable)
                .map(TransactionService::toResponse);
    }

    @Transactional
    public TransactionResponse post(Long accountId, CreateTransactionRequest request) {
        Account account = accountService.findById(accountId);
        if (account.getStatus() != Account.AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Account is not active: " + AccountNumberMasker.mask(account.getAccountNumber()));
        }
        Transaction.TransactionType type = parseType(request.type());
        BigDecimal amount = request.amount();
        BigDecimal newBalance = switch (type) {
            case DEPOSIT, TRANSFER_IN, INTEREST -> account.getBalance().add(amount);
            case WITHDRAWAL, TRANSFER_OUT, PAYMENT -> {
                if (account.getBalance().compareTo(amount) < 0) {
                    throw new IllegalArgumentException(
                            "Insufficient funds: balance " + account.getBalance()
                                    + " " + account.getCurrency()
                                    + " is less than " + amount);
                }
                yield account.getBalance().subtract(amount);
            }
        };
        account.setBalance(newBalance);
        // Holds are zero in this tier, so the available balance moves with
        // the ledger balance.
        account.setAvailableBalance(newBalance);
        accounts.save(account);

        String ref = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Transaction txn = new Transaction(ref, account, type, amount, account.getCurrency(),
                request.description(), request.relatedAccountNumber());
        return toResponse(transactions.save(txn));
    }

    /**
     * Posts simple interest for a period: interest =
     * balance × annualRatePct / 100 × days / 365, rounded to 2 decimals.
     * The interest is posted as an INTEREST transaction through
     * {@link #post}, so the balance, available balance and transaction
     * record move together in one transaction. A zero result (zero
     * balance or zero rate/days) is rejected with 400.
     */
    @Transactional
    public AccountResponse postInterest(Long accountId, java.math.BigDecimal annualRatePct,
                                        int days) {
        Account account = accountService.findById(accountId);
        if (account.getStatus() != Account.AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Account is not active: " + AccountNumberMasker.mask(account.getAccountNumber()));
        }
        BigDecimal interest = account.getBalance()
                .multiply(annualRatePct)
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(36500), 2, java.math.RoundingMode.HALF_UP);
        if (interest.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "No interest accrues for this account at " + annualRatePct
                            + "% over " + days + " days (balance " + account.getBalance() + ")");
        }
        post(accountId, new CreateTransactionRequest("INTEREST", interest,
                "Interest at " + annualRatePct + "% for " + days + " days", null));
        return AccountService.toResponse(accountService.findById(accountId));
    }

    private Transaction.TransactionType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Transaction type is required");
        }
        try {
            return Transaction.TransactionType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown transaction type: " + raw);
        }
    }

    public static TransactionResponse toResponse(Transaction t) {
        return new TransactionResponse(t.getId(), t.getTransactionRef(),
                t.getAccount().getId(), t.getAccount().getAccountNumber(),
                t.getType().name(), t.getAmount(), t.getCurrency(), t.getDescription(),
                t.getStatus().name(), t.getRelatedAccountNumber(),
                t.getDebitAccountNumber(), t.getCreditAccountNumber(), t.getCreatedAt());
    }
}
