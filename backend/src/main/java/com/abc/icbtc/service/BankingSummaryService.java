package com.abc.icbtc.service;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.Transaction;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.repository.CustomerRepository;
import com.abc.icbtc.repository.LoanRepository;
import com.abc.icbtc.repository.TransactionRepository;
import com.abc.icbtc.web.dto.BankingSummary;
import com.abc.icbtc.web.dto.ReconciliationResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Real aggregates over the banking domain — no hard-coded figures. */
@Service
public class BankingSummaryService {

    private final CustomerRepository customers;
    private final AccountRepository accounts;
    private final LoanRepository loans;
    private final TransactionRepository transactions;

    public BankingSummaryService(CustomerRepository customers, AccountRepository accounts,
                                 LoanRepository loans, TransactionRepository transactions) {
        this.customers = customers;
        this.accounts = accounts;
        this.loans = loans;
        this.transactions = transactions;
    }

    public BankingSummary getSummary() {
        return new BankingSummary(
                customers.count(),
                accounts.count(),
                accounts.sumActiveBalances(),
                loans.count(),
                loans.sumActiveOutstanding(),
                transactions.count());
    }

    /**
     * Reconciles every account: the signed sum of its
     * COMPLETED transactions (credits positive, debits negative) is
     * compared with its ledger balance, and every account where the two
     * differ is listed as a discrepancy with the difference
     * (balance − transaction sum).
     *
     * <p>The seeded demo balances are as-of balances whose history is
     * not fully in the transaction log (see BankingDataSeeder), and a
     * newly opened account carries an opening balance outside the log —
     * so a difference on such an account is the opening / as-of balance,
     * not an error. An account whose whole history was posted through
     * the API from a zero opening balance reconciles exactly to zero.
     */
    @Transactional(readOnly = true)
    public ReconciliationResponse reconcile() {
        List<Account> all = accounts.findAll();
        List<ReconciliationResponse.Discrepancy> discrepancies = new ArrayList<>();
        BigDecimal totalDiscrepancy = BigDecimal.ZERO;
        for (Account account : all) {
            BigDecimal sum = BigDecimal.ZERO;
            for (Transaction txn : transactions.findByAccountId(account.getId())) {
                if (txn.getStatus() != Transaction.TransactionStatus.COMPLETED) {
                    continue;
                }
                sum = switch (txn.getType()) {
                    case DEPOSIT, TRANSFER_IN, INTEREST -> sum.add(txn.getAmount());
                    case WITHDRAWAL, TRANSFER_OUT, PAYMENT -> sum.subtract(txn.getAmount());
                };
            }
            BigDecimal difference = account.getBalance().subtract(sum);
            if (difference.compareTo(BigDecimal.ZERO) != 0) {
                discrepancies.add(new ReconciliationResponse.Discrepancy(
                        account.getId(), account.getAccountNumber(), account.getBalance(),
                        sum, difference));
                totalDiscrepancy = totalDiscrepancy.add(difference.abs());
            }
        }
        return new ReconciliationResponse(all.size(), discrepancies.size(), totalDiscrepancy,
                discrepancies,
                "Difference is balance minus the signed sum of COMPLETED transactions. "
                        + "Seeded balances are as-of balances and opening balances are not in the "
                        + "transaction log, so those accounts show their opening balance as the "
                        + "difference; accounts posted entirely through the API from zero reconcile to zero.");
    }
}
