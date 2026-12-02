package com.abc.icbtc.service.ai;

import java.util.List;
import java.util.Locale;

/**
 * Regulations and standards relevant to core banking transformation (gap B,
 * "regulatory considerations"). Each entry lists the triggers that make it
 * relevant to a requirement, the obligations it imposes on the change, and the
 * platform controls that support those obligations.
 *
 * <p>These are <strong>relevant requirements to consider, not compliance
 * claims</strong>: the platform helps identify them and evidences controls; it
 * does not certify compliance.
 */
public final class RegulatoryCatalog {

    private RegulatoryCatalog() {
    }

    public record Regulation(String id, String name, String scope, List<String> triggers,
                             List<String> obligations, List<String> platformControls) {
        public boolean triggeredBy(String text) {
            String t = text.toLowerCase(Locale.ROOT);
            // Word-start match, so "ai" does not fire on "email" or "maintain".
            return triggers.stream().anyMatch(tr ->
                    java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(tr)).matcher(t).find());
        }
    }

    public static final String DISCLAIMER = "Relevant regulatory considerations identified for review by "
            + "Compliance. This is decision support, not a compliance determination.";

    public static final List<Regulation> ALL = List.of(
            new Regulation("BCBS-239", "BCBS 239 - Risk Data Aggregation and Reporting", "Global (systemically important banks)",
                    List.of("risk data", "reporting", "aggregation", "data lineage", "lineage", "regulatory report",
                            "data quality", "migration", "reconcil"),
                    List.of("Accurate, complete and timely risk data", "Documented data lineage from source to report",
                            "Reconciliation of migrated data to source control totals"),
                    List.of("Data-quality profiling", "Migration dry-run reconciliation (counts and sums)",
                            "Approved field mappings as lineage record")),
            new Regulation("PCI-DSS", "PCI DSS v4.0 - Payment Card Industry Data Security Standard", "Card data",
                    List.of("card", "pan", "cvv", "debit card", "credit card", "chargeback", "atm"),
                    List.of("Never store CVV; mask PAN on display", "Encrypt cardholder data at rest and in transit",
                            "Restrict and log access to cardholder data"),
                    List.of("PII redaction before external LLM calls", "Account masking in audit", "RBAC + audit log")),
            new Regulation("SOX", "Sarbanes-Oxley Act s.404 - Internal Controls over Financial Reporting", "US-listed",
                    List.of("ledger", "general ledger", "financial report", "posting", "posted", "accru", "balance", "interest accrual",
                            "fee", "reconcil", "journal"),
                    List.of("Segregation of duties for changes to financial logic", "Evidence of testing and approval",
                            "Change audit trail"),
                    List.of("Two-approver policy for HIGH risk", "Decision history", "Executable validations")),
            new Regulation("GDPR", "EU GDPR - General Data Protection Regulation", "EU/UK personal data",
                    List.of("personal data", "customer data", "email", "address", "date of birth", "consent", "erasure",
                            "retention", "privacy", "profil", "marketing"),
                    List.of("Lawful basis and purpose limitation", "Data minimisation and retention limits",
                            "Right to erasure and access", "DPIA for high-risk processing"),
                    List.of("PII redaction before external LLM calls", "Restricted-document access", "Audit log")),
            new Regulation("GLBA", "Gramm-Leach-Bliley Act - Safeguards and Privacy Rules", "US financial institutions",
                    List.of("customer data", "personal data", "privacy notice", "third party", "vendor", "sharing"),
                    List.of("Safeguard customer information", "Privacy notices", "Oversee service providers"),
                    List.of("PII redaction", "RBAC", "Vendor (LLM) data minimisation")),
            new Regulation("KYC-AML", "KYC / AML (e.g. BSA, EU AMLD6, FATF Recommendations)", "Customer onboarding",
                    List.of("kyc", "aml", "onboarding", "identity", "sanction", "screening", "beneficial owner",
                            "suspicious", "transaction monitoring", "cdd", "edd"),
                    List.of("Customer due diligence before account opening", "Sanctions and PEP screening",
                            "Suspicious activity monitoring and reporting", "Record retention (5+ years)"),
                    List.of("KYC verification endpoint", "Audit log", "Approval workflow")),
            new Regulation("SR-11-7", "Fed SR 11-7 / OCC 2011-12 - Model Risk Management", "Models incl. AI/ML",
                    List.of("model", "ai", "machine learning", "llm", "score", "scoring", "credit decision", "automat"),
                    List.of("Model inventory and validation", "Ongoing performance monitoring",
                            "Human oversight of model outputs"),
                    List.of("AI evaluation harness (golden set)", "Prompt/model versioning on outputs",
                            "Human approval gates", "Grounding check")),
            new Regulation("ISO-20022", "ISO 20022 - Financial Messaging Standard", "Payments messaging",
                    List.of("payment", "swift", "sepa", "pacs", "pain.001", "camt", "mt103", "wire", "cross-border",
                            "remittance", "message format"),
                    List.of("Structured remittance and party data", "Coexistence of MT and MX formats during migration",
                            "Data truncation rules"),
                    List.of("Interface contract diff", "API modernization plans")),
            new Regulation("DORA", "EU DORA - Digital Operational Resilience Act", "EU financial entities",
                    List.of("outage", "resilience", "incident", "third party", "cloud", "availability", "recovery",
                            "batch failure", "rollback", "cutover"),
                    List.of("ICT risk management and resilience testing", "Incident classification and reporting",
                            "Third-party ICT risk register"),
                    List.of("Circuit breaker + fallback", "Readiness checklist", "Dual-run reconciliation")),
            new Regulation("EU-AI-ACT", "EU AI Act - Regulation (EU) 2024/1689", "AI systems in the EU",
                    List.of("ai", "llm", "model", "automated decision", "creditworth", "credit scor", "chatbot", "copilot"),
                    List.of("Transparency that users interact with AI", "Human oversight",
                            "High-risk classification for creditworthiness assessment", "Logging and traceability"),
                    List.of("AI vs rule provenance labels", "Human approval gates", "Audit log with model/prompt version")),
            new Regulation("CONSUMER-DUTY", "Consumer protection (e.g. UK Consumer Duty, US UDAAP, Reg E)",
                    "Retail customers",
                    List.of("fee", "overdraft", "interest rate", "notification", "notify", "sms", "alert", "customer communication",
                            "complaint", "dispute", "charge", "pricing"),
                    List.of("Fair value and clear communication of charges", "Advance notice of rate or fee changes",
                            "Error resolution timelines for electronic transfers"),
                    List.of("Notification service", "Test generation for customer-facing rules")));

    public static List<Regulation> triggeredBy(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return ALL.stream().filter(r -> r.triggeredBy(text)).toList();
    }
}
