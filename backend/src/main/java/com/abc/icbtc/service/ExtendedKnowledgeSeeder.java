package com.abc.icbtc.service;

import com.abc.icbtc.repository.KnowledgeDocumentRepository;
import com.abc.icbtc.web.dto.CreateKnowledgeDocumentRequest;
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
 * Ten additional synthetic ABC Bank documents (gap B-A "thin corpus"): overdraft,
 * interest accrual, card disputes, ISO 20022, regulatory obligations,
 * notifications, retention/privacy, ledger posting and reconciliation,
 * incident response and modernization coexistence. Idempotent per title, so
 * it also tops up databases seeded by earlier versions. All content is
 * fictional demo material, not real bank policy.
 */
@Component
@Order(4)
public class ExtendedKnowledgeSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ExtendedKnowledgeSeeder.class);

    private final KnowledgeDocumentService documentService;
    private final KnowledgeDocumentRepository documents;

    public ExtendedKnowledgeSeeder(KnowledgeDocumentService documentService, KnowledgeDocumentRepository documents) {
        this.documentService = documentService;
        this.documents = documents;
    }

    record Doc(String title, String source, String content) {
    }

    static final List<Doc> DOCS = List.of(
            new Doc("Overdraft Policy", "Internal product policy / overdraft-policy.md", """
                    ABC Bank offers an arranged overdraft on current accounts to customers aged 18 or over with a
                    verified KYC status. The standard arranged overdraft limit is 1,000 US dollars and the maximum
                    limit is 5,000 US dollars, subject to an affordability check. An unarranged overdraft is not
                    permitted: a payment that would take the account below its arranged limit must be declined.
                    Overdraft interest is charged at 19.9 percent annual rate on the overdrawn balance, calculated
                    daily. There is no monthly overdraft fee. Customers must be notified by SMS or email when their
                    account enters the overdraft and when it reaches 80 percent of the limit. Overdraft limits are
                    reviewed every 12 months; a limit may only be reduced after 30 days' written notice.
                    """),
            new Doc("Interest Accrual and Posting Rules", "Internal finance standard / interest-accrual.md", """
                    Interest on deposit accounts accrues daily on the end-of-day ledger balance using the
                    actual/365 day-count convention. Daily accrual amounts are calculated with at least six decimal
                    places and rounded half-even to two decimal places only when interest is posted. Accrued
                    interest is posted to the account on the last business day of each month by the nightly batch.
                    Tiered rates apply per balance band, not to the whole balance. The legacy system truncated each
                    daily accrual to whole cents, which under-pays customers by up to 0.5 cents per day per account;
                    the modern ledger must not truncate. Any change to interest calculation requires two approvers
                    and a dual-run comparison over at least one full month-end before cut-over.
                    """),
            new Doc("Card Disputes and Chargebacks", "Internal operations runbook / card-disputes.md", """
                    A customer may dispute a debit card transaction within 60 days of the statement date. For
                    electronic fund transfer errors the bank must investigate and resolve the dispute within 10
                    business days, or give provisional credit within 10 business days and resolve within 45 days.
                    The full card number (PAN) must never be stored in dispute notes; only the last four digits may
                    be displayed. Card verification values must never be stored. Chargebacks are raised with the
                    card scheme within 120 days of the transaction date.
                    """),
            new Doc("ISO 20022 Payments Migration Notes", "Internal architecture note / iso20022-migration.md", """
                    ABC Bank is migrating cross-border and high-value payments from SWIFT MT messages to ISO 20022
                    MX messages. Customer credit transfers move from MT103 to pacs.008 and statements from MT940 to
                    camt.053. During coexistence the payment engine must accept both formats and translate between
                    them. Structured remittance information and full party names and addresses must be preserved;
                    truncation to MT field lengths must be logged as a data-quality warning. The legacy payment
                    interface uses fixed-width fields of 35 characters for names, while pacs.008 allows 140
                    characters.
                    """),
            new Doc("Regulatory Obligations Summary for Core Banking Change", "Internal compliance guide / reg-obligations.md", """
                    Changes to core banking systems must consider the following obligations. BCBS 239 requires
                    accurate, complete and timely risk data with documented lineage; migrated data must be
                    reconciled to source control totals. SOX section 404 requires segregation of duties, testing
                    evidence and an audit trail for changes affecting financial reporting, including interest and fee
                    logic. GDPR requires data minimisation, retention limits and honouring erasure requests for
                    personal data. PCI DSS requires the PAN to be masked and the CVV never stored. KYC and AML rules
                    require customer due diligence before account opening and suspicious activity reporting. Model
                    risk guidance (SR 11-7) and the EU AI Act require human oversight, validation and logging for AI
                    used in banking decisions.
                    """),
            new Doc("Customer Notification Standards", "Internal customer standard / notification-standards.md", """
                    Customers must receive at least 30 days' advance notice of any increase in interest rates on
                    borrowing or any new or increased fee. A failed outgoing payment must be notified by SMS or push
                    notification within 5 minutes and by email within 1 hour. Notifications must not contain the full
                    account number; use the last four digits. Marketing messages require explicit consent, while
                    service notifications do not. Every notification sent is logged with its channel and timestamp
                    for at least 2 years.
                    """),
            new Doc("Data Retention and Privacy Policy", "Internal compliance policy / data-retention.md", """
                    Transaction records are retained for 7 years after the end of the financial year in which they
                    occurred. KYC records are retained for 5 years after the customer relationship ends. Personal data
                    not subject to a legal retention obligation must be erased within 30 days of a valid erasure
                    request. Personal data must not be sent to external services unless it is necessary for the
                    purpose and protected by contract; identifiers should be redacted or pseudonymised before any
                    transfer to third-party AI services.
                    """),
            new Doc("Ledger Posting and Reconciliation Standard", "Internal finance standard / ledger-posting.md", """
                    Every financial movement is posted as a balanced double entry: the sum of debits equals the sum of
                    credits. Each posting request must carry an idempotency key; a repeated request with the same key
                    must not create a second posting. The ledger is reconciled daily: the account balance must equal
                    the signed sum of its posted transactions with zero tolerance. During migration, record counts
                    and balance totals per currency must match between the legacy source and the new ledger before
                    cut-over; any difference must be explained and approved.
                    """),
            new Doc("Incident and Outage Response", "Internal operations policy / incident-response.md", """
                    A major ICT incident affecting payments or customer access must be classified within 1 hour and
                    reported to the regulator within 4 hours of classification, in line with DORA. If the nightly
                    batch fails, the incident process starts and balances are rolled back to the previous night's
                    position. Every critical service must have a documented recovery time objective; for payments the
                    recovery time objective is 2 hours. Third-party ICT providers, including cloud and AI providers,
                    are recorded in the third-party risk register.
                    """),
            new Doc("Modernization Coexistence and Cut-over Approach", "Internal architecture note / coexistence.md", """
                    Legacy applications are modernised with the strangler pattern: new services take over one
                    capability at a time behind an API gateway, while the legacy system keeps running. Before a
                    capability is switched over, the old and new implementations run in parallel (dual-run) for at
                    least two full business cycles, including a month-end, and their outputs are reconciled. Cut-over
                    requires zero unexplained reconciliation differences, an approved rollback plan, and sign-off by
                    two approvers for high-risk applications. Domain events are published to Kafka so downstream
                    systems such as notifications and reporting stay in sync during coexistence.
                    """));

    @Override
    public void run(String... args) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "system-seeder", null, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
        int added = 0;
        try {
            for (Doc d : DOCS) {
                boolean exists = documents.findAll().stream().anyMatch(k -> d.title().equals(k.getTitle()));
                if (!exists) {
                    documentService.ingest(new CreateKnowledgeDocumentRequest(d.title(), d.source(),
                            d.content().replaceAll("\\s*\\n\\s*", " ").trim()));
                    added++;
                }
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
        if (added > 0) {
            log.info("Seeded {} extended knowledge documents", added);
        }
    }
}
