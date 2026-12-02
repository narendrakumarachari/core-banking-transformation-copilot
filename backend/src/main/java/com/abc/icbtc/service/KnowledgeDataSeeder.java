package com.abc.icbtc.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Seeds the Knowledge Assistant's synthetic ABC Bank documentation on a
 * fresh database — and only then. If any documents already exist, seeding
 * is skipped entirely. All content is fictional.
 *
 * <p>ingestion requires an ADMINISTRATOR, SOLUTION_
 * ARCHITECT or DATA_ENGINEER role, so the seeder runs under a temporary
 * system ADMINISTRATOR authentication while it ingests. The authentication
 * is cleared before the seeder returns.
 */
@Component
@Order(3)
public class KnowledgeDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeDataSeeder.class);

    private final KnowledgeDocumentService documentService;

    public KnowledgeDataSeeder(KnowledgeDocumentService documentService) {
        this.documentService = documentService;
    }

    @Override
    public void run(String... args) {
        if (documentService.list(org.springframework.data.domain.Pageable.ofSize(1))
                .getTotalElements() > 0) {
            log.info("Knowledge documents already exist, skipping seed");
            return;
        }
        // Ingestion requires a privileged role: seed under
        // a temporary system ADMINISTRATOR authentication.
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("system-seeder", null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
        try {
            ingest("ABC Bank Savings Account — Product Guide",
                    "Internal product documentation / savings-account-guide.md",
                    SAVINGS_GUIDE);
            ingest("Payment Failure Investigation Workflow",
                    "Internal operations runbook / payment-failure-runbook.md",
                    PAYMENT_FAILURES);
            ingest("Loan Origination Process",
                    "Internal process documentation / loan-origination-process.md",
                    LOAN_ORIGINATION);
            ingest("Data Migration Field-Mapping Guide",
                    "Internal migration documentation / field-mapping-guide.md",
                    FIELD_MAPPING);
            ingest("Core Banking Nightly Batch Schedule",
                    "Internal operations schedule / nightly-batch-schedule.md",
                    NIGHTLY_BATCH);
            ingest("KYC and AML Onboarding Policy Summary",
                    "Internal compliance policy / kyc-aml-onboarding-policy.md",
                    KYC_AML);
        } finally {
            SecurityContextHolder.clearContext();
        }
        log.info("Seeded 6 knowledge documents");
    }

    private void ingest(String title, String source, String content) {
        documentService.ingest(new com.abc.icbtc.web.dto.CreateKnowledgeDocumentRequest(
                title, source, content));
    }

    private static final String SAVINGS_GUIDE = """
            The ABC Bank Savings Account is the bank's standard interest-bearing deposit account for individual \
            customers. Every savings account earns interest at a variable annual rate, currently 3.25 percent, \
            calculated on the daily closing balance and credited to the account on the last day of each month. \
            The minimum opening deposit is 100 US dollars, and there is no monthly maintenance fee as long as \
            the average monthly balance stays above 500 US dollars.

            Customers can deposit funds by cash at any branch, by cheque, by direct payroll deposit, or by \
            electronic transfer from another ABC Bank account or an external bank. Withdrawals are available \
            at branches, ATMs, and through online and mobile banking. The daily ATM withdrawal limit is \
            1,000 US dollars, and the daily online transfer limit is 5,000 US dollars. Larger withdrawals \
            require a branch visit with photo identification.

            A savings account can be opened online in about ten minutes. The applicant needs a government-issued \
            photo ID, proof of address, and a tax identification number. Joint accounts are supported, with up \
            to two account holders, and a minor account can be opened by a parent or legal guardian for a \
            child under 18. Dormant accounts — those with no customer-initiated transaction for 12 months — \
            are flagged for review and reactivated only after identity verification at a branch.

            Interest is paid on balances up to 250,000 US dollars; balances above that threshold earn the \
            standard rate on the first 250,000 and a reduced rate of 1.50 percent on the remainder. Statements \
            are issued monthly by email or post, and customers can download up to 24 months of statements \
            from online banking. The Savings Account is covered by the national deposit insurance scheme up \
            to the statutory limit.
            """;

    private static final String PAYMENT_FAILURES = """
            When a payment fails at ABC Bank, the first step is to identify the failure stage from the \
            payment log: initiation, validation, clearing, or settlement. Validation failures are the most \
            common and usually mean an incorrect account number, an insufficient balance, or a limit breach. \
            Clearing failures typically involve the receiving bank rejecting the payment, while settlement \
            failures indicate a problem with the clearing house or the nightly batch window.

            The investigation workflow starts in the Payment Engine operations console. Search for the payment \
            by its transaction reference, then open the event trail to see each processing step and its status \
            code. The most frequent status codes are INSUFFICIENT_FUNDS, INVALID_ACCOUNT, LIMIT_EXCEEDED, and \
            TIMEOUT. For TIMEOUT failures, check whether the payment was retried automatically; the engine \
            retries timed-out payments up to three times with a five-minute gap before marking them failed.

            If the failure is INSUFFICIENT_FUNDS, confirm the balance at the time of the attempt and whether \
            a pending authorisation was holding funds. If the failure is INVALID_ACCOUNT, verify the account \
            number against the customer record and check whether the account was closed or frozen. For \
            LIMIT_EXCEEDED, check both the per-transaction limit and the daily limit for the channel used. \
            Escalate to the payments engineering team if the same failure code appears for more than \
            five payments from different customers within one hour.

            Every investigation must be documented in the incident log with the transaction reference, the \
            failure code, the root cause, and the resolution. Customers must be notified within one business \
            day if their payment failed, and a corrected payment must be offered or the funds released back \
            to the source account within two business days.
            """;

    private static final String LOAN_ORIGINATION = """
            Loan origination at ABC Bank follows five stages: application, credit assessment, underwriting, \
            approval, and disbursement. The application stage captures the customer's identity, income, \
            employment, existing obligations, and the requested loan amount and term. Applications can be \
            started online, at a branch, or through the mobile app, and the applicant receives a reference \
            number to track progress.

            Credit assessment pulls the applicant's credit report and computes an internal credit score from \
            payment history, outstanding debt, length of credit history, and recent enquiries. Applicants with \
            a score below 600 are declined automatically unless a senior underwriter overrides with a written \
            justification. The debt-to-income ratio must not exceed 45 percent for personal loans and \
            40 percent for home loans. Employment must be verified for all loans above 25,000 US dollars.

            Underwriting checks affordability using verified income and the proposed monthly repayment, and \
            confirms collateral where required: a property valuation for home loans, and a vehicle valuation \
            for auto loans. The underwriter may request additional documents, such as bank statements for \
            the last three months or proof of additional income. The target turnaround is three business \
            days from a complete application to a decision.

            Approval requires two sign-offs for loans above 100,000 US dollars: the underwriter and a senior \
            credit manager. Once approved, the offer letter states the principal, the annual interest rate, \
            the term in months, the monthly repayment, and any fees. Disbursement happens only after the \
            customer accepts the offer and signs the loan agreement; funds are credited to the customer's \
            ABC Bank account, and the first repayment is due one month after disbursement.
            """;

    private static final String FIELD_MAPPING = """
            The data migration from the legacy core banking system to the new platform is driven by a \
            field-mapping guide. Each legacy field is mapped to exactly one target field, with a data type, \
            a transformation rule, and a validation rule. The most important customer mapping is \
            CUST_ACCT -> account, which links the legacy customer account number to the new account entity. \
            Other core mappings are CUST_NAME -> customer.fullName, CUST_DOB -> customer.dateOfBirth, \
            ACCT_BAL -> account.balance, and ACCT_CURR -> account.currency.

            Transformation rules handle format differences between the systems. Legacy dates are stored as \
            YYYYMMDD strings and must be converted to ISO dates. Legacy amounts are stored in cents as \
            integers and must be divided by 100 to become decimal currency values. Legacy status codes are \
            translated through a lookup table: code A means ACTIVE, code D means DORMANT, and code C means \
            CLOSED. Any record whose status code is not in the lookup table is quarantined for manual review.

            Validation runs after every migration batch. The checks include: every migrated account must \
            reference an existing customer, every balance must be non-negative, every account number must \
            be unique, and the total of migrated balances must reconcile with the legacy control total \
            within a tolerance of one cent per account. Failed records are written to the exception queue \
            with the source record identifier and the failed rule, and the batch is not marked complete \
            until all exceptions are resolved or explicitly waived by the data migration lead.

            Migration runs in waves by product: savings accounts first, then current accounts, then loans. \
            Each wave starts with a 1 percent pilot, followed by a 10 percent sample, and only then the full \
            wave. A rollback plan exists for every wave, restoring the legacy system as the system of record \
            until the wave is confirmed. The migration is currently 28 percent complete, with savings \
            accounts fully migrated and current accounts in progress.
            """;

    private static final String NIGHTLY_BATCH = """
            The core banking nightly batch runs every night between 22:00 and 04:00 Central Time. The batch \
            window is divided into four phases: extraction, processing, reconciliation, and reporting. \
            Extraction pulls the day's transactions, account changes, and standing instructions from the \
            online systems and freezes them into batch input files. No online updates are accepted into the \
            batch after 22:00; late transactions are picked up by the following night's run.

            Processing applies interest accrual, fee calculation, loan repayment schedules, and standing \
            orders. Interest is accrued daily and posted monthly. Loan repayments are deducted on their due \
            dates, and failed deductions are retried once the next morning before being flagged as missed. \
            Standing orders are executed in the order they were created, and any standing order that fails \
            due to insufficient funds is skipped and reported rather than blocking the rest of the batch.

            Reconciliation compares the batch output totals against the online control totals: transaction \
            counts, total debits, total credits, and the closing balance per account. Any difference stops \
            the batch and pages the batch operations team. The team must resolve the difference and rerun \
            the affected phase; the batch is never forced through with an unresolved difference. Once \
            reconciliation passes, the reporting phase generates statements, regulatory extracts, and the \
            management dashboard feed.

            The batch is monitored from the operations console, and the on-call engineer is paged if any \
            phase exceeds its expected duration by more than 30 minutes. A full batch failure triggers the \
            incident process and a rollback to the previous night's balances. The batch must complete by \
            04:00 so that online banking and branch systems open with fresh data at 06:00.
            """;

    private static final String KYC_AML = """
            ABC Bank's Know Your Customer and Anti-Money Laundering policy requires every new customer to \
            be identified and verified before an account is opened. Identification collects the customer's \
            full legal name, date of birth, residential address, and tax identification number. Verification \
            uses a government-issued photo ID and proof of address dated within the last three months. \
            Business customers must additionally provide registration documents, the list of beneficial \
            owners holding 25 percent or more, and the identity of the authorised signatories.

            Risk rating assigns every customer a risk level of low, medium, or high. High-risk customers \
            include politically exposed persons, customers from high-risk jurisdictions, and customers \
            whose business involves cash-intensive activity. High-risk customers require enhanced due \
            diligence: source of funds and source of wealth must be documented, and the relationship must \
            be approved by the compliance officer. All customers are screened against sanctions lists and \
            adverse media at onboarding and again every month.

            Transaction monitoring watches for suspicious activity, including structuring — multiple deposits \
            just below the 10,000 US dollar reporting threshold — rapid movement of funds through multiple \
            accounts, and transactions inconsistent with the customer's known profile. Alerts are triaged by \
            the AML team within two business days, and confirmed suspicious activity is reported to the \
            financial intelligence unit within 30 days. Records of customer due diligence must be retained \
            for five years after the relationship ends.
            """;
}
