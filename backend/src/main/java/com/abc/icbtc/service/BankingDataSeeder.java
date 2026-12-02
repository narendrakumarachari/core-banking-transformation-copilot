package com.abc.icbtc.service;

import com.abc.icbtc.domain.Account;
import com.abc.icbtc.domain.Customer;
import com.abc.icbtc.domain.Loan;
import com.abc.icbtc.domain.Transaction;
import com.abc.icbtc.repository.AccountRepository;
import com.abc.icbtc.repository.CustomerRepository;
import com.abc.icbtc.repository.LoanRepository;
import com.abc.icbtc.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Seeds synthetic ABC Bank core-banking data on a fresh database — and only
 * then. If any customers already exist, seeding is skipped entirely.
 *
 * <p>Seeded balances are as-of balances; the seeded transactions are recent
 * history for those accounts (they are not replayed into the balances).
 * All names, emails and numbers are fictional.
 */
@Component
@Order(2)
public class BankingDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(BankingDataSeeder.class);

    private final CustomerRepository customers;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LoanRepository loans;

    public BankingDataSeeder(CustomerRepository customers, AccountRepository accounts,
                             TransactionRepository transactions, LoanRepository loans) {
        this.customers = customers;
        this.accounts = accounts;
        this.transactions = transactions;
        this.loans = loans;
    }

    @Override
    public void run(String... args) {
        if (customers.count() > 0) {
            log.info("Banking data already exists ({} customers), skipping seed", customers.count());
            return;
        }

        Customer priya = customer("CUST-1001", "Priya", "Sharma", "priya.sharma@example.com",
                "214-555-0101", LocalDate.of(1988, 4, 12), "1200 Main St, Dallas, TX");
        Customer marcus = customer("CUST-1002", "Marcus", "Chen", "marcus.chen@example.com",
                "972-555-0102", LocalDate.of(1979, 9, 3), "4500 Belt Line Rd, Addison, TX");
        Customer aisha = customer("CUST-1003", "Aisha", "Patel", "aisha.patel@example.com",
                "469-555-0103", LocalDate.of(1995, 1, 27), "88 Elm St, Frisco, TX");
        Customer robert = customer("CUST-1004", "Robert", "Nguyen", "robert.nguyen@example.com",
                "214-555-0104", LocalDate.of(1972, 11, 19), "2200 Oak Lawn Ave, Dallas, TX");
        Customer sofia = customer("CUST-1005", "Sofia", "Garcia", "sofia.garcia@example.com",
                "817-555-0105", LocalDate.of(1991, 6, 8), "15 Sundance Sq, Fort Worth, TX");
        Customer acme = business("CUST-1006", "Acme", "Retail Group", "finance@acme-retail.example.com",
                "214-555-0106", "500 Commerce St, Dallas, TX");

        Account priyaSav = account("SAV-100001", priya, Account.AccountType.SAVINGS, "18420.55");
        Account priyaCur = account("CUR-100002", priya, Account.AccountType.CURRENT, "5320.10");
        Account marcusSav = account("SAV-100003", marcus, Account.AccountType.SAVINGS, "42100.00");
        Account marcusCur = account("CUR-100004", marcus, Account.AccountType.CURRENT, "12875.40");
        Account aishaSav = account("SAV-100005", aisha, Account.AccountType.SAVINGS, "9640.25");
        Account aishaFd = account("FD-100006", aisha, Account.AccountType.FIXED_DEPOSIT, "25000.00");
        Account robertSav = account("SAV-100007", robert, Account.AccountType.SAVINGS, "67340.80");
        Account robertCur = account("CUR-100008", robert, Account.AccountType.CURRENT, "2910.55");
        Account sofiaSav = account("SAV-100009", sofia, Account.AccountType.SAVINGS, "14230.00");
        Account acmeCur = account("CUR-100010", acme, Account.AccountType.CURRENT, "184500.75");

        txn(priyaSav, Transaction.TransactionType.DEPOSIT, "2500.00", "Payroll deposit — Acme Retail Group", null);
        txn(priyaSav, Transaction.TransactionType.WITHDRAWAL, "320.00", "ATM withdrawal — Main St branch", null);
        txn(priyaSav, Transaction.TransactionType.PAYMENT, "1450.00", "Rent payment", null);
        txn(priyaCur, Transaction.TransactionType.DEPOSIT, "800.00", "Mobile cheque deposit", null);
        txn(priyaCur, Transaction.TransactionType.TRANSFER_OUT, "500.00", "Transfer to savings", "SAV-100001");
        txn(marcusSav, Transaction.TransactionType.INTEREST, "86.40", "Monthly savings interest", null);
        txn(marcusSav, Transaction.TransactionType.DEPOSIT, "5000.00", "Quarterly bonus deposit", null);
        txn(marcusCur, Transaction.TransactionType.PAYMENT, "212.75", "Utility bill — TXU Energy", null);
        txn(marcusCur, Transaction.TransactionType.WITHDRAWAL, "400.00", "ATM withdrawal — Galleria", null);
        txn(aishaSav, Transaction.TransactionType.DEPOSIT, "1200.00", "Payroll deposit", null);
        txn(aishaSav, Transaction.TransactionType.TRANSFER_OUT, "1000.00", "Transfer to fixed deposit", "FD-100006");
        txn(aishaFd, Transaction.TransactionType.INTEREST, "104.17", "Monthly fixed-deposit interest", null);
        txn(robertSav, Transaction.TransactionType.DEPOSIT, "3200.00", "Payroll deposit", null);
        txn(robertSav, Transaction.TransactionType.PAYMENT, "1890.00", "Mortgage payment — ABC Home Loan", null);
        txn(robertCur, Transaction.TransactionType.PAYMENT, "96.50", "Internet bill", null);
        txn(sofiaSav, Transaction.TransactionType.DEPOSIT, "1750.00", "Payroll deposit", null);
        txn(sofiaSav, Transaction.TransactionType.WITHDRAWAL, "150.00", "ATM withdrawal", null);
        txn(acmeCur, Transaction.TransactionType.DEPOSIT, "42500.00", "Weekly card settlements", null);
        txn(acmeCur, Transaction.TransactionType.PAYMENT, "18200.00", "Supplier payment — Northwind Traders", null);
        txn(acmeCur, Transaction.TransactionType.TRANSFER_OUT, "25000.00", "Payroll run", null);

        loan("LOAN-1001", marcus, marcusCur, Loan.LoanType.HOME,
                "385000.00", "6.25", 360, "342180.50");
        loan("LOAN-1002", aisha, aishaSav, Loan.LoanType.AUTO,
                "28500.00", "7.10", 60, "21480.00");
        loan("LOAN-1003", robert, robertSav, Loan.LoanType.PERSONAL,
                "15000.00", "9.75", 36, "8250.00");

        log.info("Seeded 6 customers, 10 accounts, 20 transactions, 3 loans");
    }

    private Customer customer(String number, String first, String last, String email,
                              String phone, LocalDate dob, String address) {
        return customers.save(new Customer(number, first, last, email, phone, dob, address,
                Customer.CustomerType.INDIVIDUAL));
    }

    private Customer business(String number, String first, String last, String email,
                              String phone, String address) {
        return customers.save(new Customer(number, first, last, email, phone, null, address,
                Customer.CustomerType.BUSINESS));
    }

    private Account account(String number, Customer owner, Account.AccountType type, String balance) {
        return accounts.save(new Account(number, owner, type, "USD", new BigDecimal(balance)));
    }

    private void txn(Account account, Transaction.TransactionType type, String amount,
                     String description, String related) {
        transactions.save(new Transaction(
                "TXN-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                account, type, new BigDecimal(amount), "USD", description, related));
    }

    private void loan(String number, Customer owner, Account account, Loan.LoanType type,
                      String principal, String rate, int termMonths, String outstanding) {
        loans.save(new Loan(number, owner, account, type, new BigDecimal(principal),
                new BigDecimal(rate), termMonths, new BigDecimal(outstanding)));
    }
}
