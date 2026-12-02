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
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * A loan held by a {@link Customer}. The linked {@link Account} (when set)
 * is the disbursement / repayment account. Synthetic demo data only.
 */
@Entity
@Table(name = "loans")
public class Loan {

    public enum LoanType {
        PERSONAL, HOME, AUTO, BUSINESS
    }

    public enum LoanStatus {
        ACTIVE, PAID_OFF, DEFAULTED, CLOSED
    }

    /** Repayment state. OVERDUE is a defined state; no due-date tracking exists yet. */
    public enum RepaymentStatus {
        CURRENT, OVERDUE, PAID_OFF
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_number", nullable = false, unique = true, length = 20)
    private String loanNumber;

    // EAGER: every Loan DTO needs the customer name (and account number),
    // and the app runs with open-in-view disabled, so a lazy proxy would
    // fail outside a session.
    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LoanType type;

    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAmount;

    @Column(name = "interest_rate_annual_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRateAnnualPct;

    @Column(name = "term_months", nullable = false)
    private int termMonths;

    @Column(name = "outstanding_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal outstandingBalance;

    /** Monthly EMI, computed from principal / rate / term at creation. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal emi = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "repayment_status", nullable = false, length = 20)
    private RepaymentStatus repaymentStatus = RepaymentStatus.CURRENT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LoanStatus status = LoanStatus.ACTIVE;

    @Column(name = "disbursed_at", nullable = false, updatable = false)
    private Instant disbursedAt = Instant.now();

    protected Loan() {
        // JPA
    }

    public Loan(String loanNumber, Customer customer, Account account, LoanType type,
                BigDecimal principalAmount, BigDecimal interestRateAnnualPct,
                int termMonths, BigDecimal outstandingBalance) {
        this.loanNumber = loanNumber;
        this.customer = customer;
        this.account = account;
        this.type = type;
        this.principalAmount = principalAmount;
        this.interestRateAnnualPct = interestRateAnnualPct;
        this.termMonths = termMonths;
        this.outstandingBalance = outstandingBalance;
        this.emi = computeEmi(principalAmount, interestRateAnnualPct, termMonths);
    }

    /**
     * Monthly EMI for a reducing-balance loan: P·r·(1+r)^n / ((1+r)^n − 1)
     * with r = annual rate / 1200. A zero rate repays principal evenly.
     * Rounded to 2 decimals (HALF_UP).
     */
    public static BigDecimal computeEmi(BigDecimal principal, BigDecimal annualRatePct,
                                        int termMonths) {
        if (principal == null || termMonths <= 0) {
            return BigDecimal.ZERO;
        }
        if (annualRatePct == null || annualRatePct.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(BigDecimal.valueOf(termMonths), 2, RoundingMode.HALF_UP);
        }
        double r = annualRatePct.doubleValue() / 1200.0;
        double factor = Math.pow(1 + r, termMonths);
        double emi = principal.doubleValue() * r * factor / (factor - 1);
        return new BigDecimal(emi, new MathContext(10)).setScale(2, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public String getLoanNumber() {
        return loanNumber;
    }

    public Customer getCustomer() {
        return customer;
    }

    public Account getAccount() {
        return account;
    }

    public LoanType getType() {
        return type;
    }

    public BigDecimal getPrincipalAmount() {
        return principalAmount;
    }

    public BigDecimal getInterestRateAnnualPct() {
        return interestRateAnnualPct;
    }

    public int getTermMonths() {
        return termMonths;
    }

    public BigDecimal getOutstandingBalance() {
        return outstandingBalance;
    }

    public void setOutstandingBalance(BigDecimal outstandingBalance) {
        this.outstandingBalance = outstandingBalance;
    }

    public BigDecimal getEmi() {
        return emi;
    }

    public RepaymentStatus getRepaymentStatus() {
        return repaymentStatus;
    }

    public void setRepaymentStatus(RepaymentStatus repaymentStatus) {
        this.repaymentStatus = repaymentStatus;
    }

    public LoanStatus getStatus() {
        return status;
    }

    public void setStatus(LoanStatus status) {
        this.status = status;
    }

    public Instant getDisbursedAt() {
        return disbursedAt;
    }
}
