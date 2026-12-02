package com.abc.icbtc.service.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Shared banking vocabulary used by retrieval (concept expansion), the
 * requirement rule engine (entity detection, gap B) and mapping inference
 * (legacy abbreviation expansion, gap C).
 */
public final class BankingLexicon {

    private BankingLexicon() {
    }

    /** Concept -> surface forms. Retrieval maps every surface form to its concept. */
    public static final Map<String, List<String>> CONCEPTS = Map.ofEntries(
            Map.entry("interest", List.of("interest", "rate", "return", "yield", "apr", "aer", "apy", "earn", "earning")),
            Map.entry("deposit", List.of("deposit", "deposits", "savings", "saving", "saver")),
            Map.entry("account", List.of("account", "accounts", "acct", "ledger")),
            Map.entry("customer", List.of("customer", "customers", "client", "clients", "holder", "member")),
            Map.entry("payment", List.of("payment", "payments", "transfer", "transfers", "remittance", "wire", "ach",
                    "sepa", "swift", "settlement", "clearing")),
            Map.entry("failure", List.of("failure", "failed", "fail", "failing", "rejected", "returned", "bounce", "error")),
            Map.entry("loan", List.of("loan", "loans", "lending", "credit", "mortgage", "borrow", "borrower", "repayment")),
            Map.entry("kyc", List.of("kyc", "aml", "onboarding", "onboard", "identity", "verification", "cdd", "edd",
                    "sanctions", "screening")),
            Map.entry("fee", List.of("fee", "fees", "charge", "charges", "penalty", "commission")),
            Map.entry("overdraft", List.of("overdraft", "overdrawn", "od", "negative")),
            Map.entry("batch", List.of("batch", "nightly", "eod", "end-of-day", "overnight", "job", "jobs", "schedule")),
            Map.entry("migration", List.of("migration", "migrate", "mapping", "conversion", "cutover", "legacy")),
            Map.entry("card", List.of("card", "cards", "debit", "pan", "chargeback", "dispute")),
            Map.entry("balance", List.of("balance", "balances", "amount", "funds")),
            Map.entry("statement", List.of("statement", "statements", "report", "reporting")),
            Map.entry("privacy", List.of("privacy", "personal", "pii", "gdpr", "consent", "erasure", "retention")),
            Map.entry("fraud", List.of("fraud", "suspicious", "anomaly", "aml-alert")),
            Map.entry("notification", List.of("notification", "notify", "alert", "sms", "email", "message")));

    private static final Map<String, String> SURFACE_TO_CONCEPT = new LinkedHashMap<>();

    static {
        CONCEPTS.forEach((concept, forms) -> forms.forEach(f -> SURFACE_TO_CONCEPT.putIfAbsent(f, concept)));
    }

    /** The concept a word belongs to, or null. */
    public static String conceptOf(String word) {
        return word == null ? null : SURFACE_TO_CONCEPT.get(word.toLowerCase(Locale.ROOT));
    }

    /** Legacy field abbreviation -> canonical word (mapping inference). */
    public static final Map<String, String> ABBREVIATIONS = Map.ofEntries(
            Map.entry("cust", "customer"), Map.entry("cus", "customer"), Map.entry("cli", "customer"),
            Map.entry("acct", "account"), Map.entry("acc", "account"), Map.entry("ac", "account"),
            Map.entry("bal", "balance"), Map.entry("ledg", "balance"), Map.entry("curr", "currency"),
            Map.entry("ccy", "currency"), Map.entry("cur", "currency"), Map.entry("dob", "dateofbirth"),
            Map.entry("brth", "dateofbirth"), Map.entry("bdt", "dateofbirth"), Map.entry("dt", "date"),
            Map.entry("nm", "name"), Map.entry("fnm", "firstname"), Map.entry("fname", "firstname"),
            Map.entry("lnm", "lastname"), Map.entry("lname", "lastname"), Map.entry("snm", "lastname"),
            Map.entry("addr", "address"), Map.entry("adr", "address"), Map.entry("amt", "amount"),
            Map.entry("txn", "transaction"), Map.entry("tran", "transaction"), Map.entry("trn", "transaction"),
            Map.entry("stat", "status"), Map.entry("sts", "status"), Map.entry("st", "status"),
            Map.entry("typ", "type"), Map.entry("tp", "type"), Map.entry("no", "number"), Map.entry("nbr", "number"),
            Map.entry("num", "number"), Map.entry("nr", "number"), Map.entry("opn", "opened"),
            Map.entry("open", "opened"), Map.entry("int", "interest"), Map.entry("rt", "rate"),
            Map.entry("ln", "loan"), Map.entry("prin", "principal"), Map.entry("prn", "principal"),
            Map.entry("trm", "term"), Map.entry("mths", "months"), Map.entry("mos", "months"),
            Map.entry("outst", "outstanding"), Map.entry("os", "outstanding"), Map.entry("ph", "phone"),
            Map.entry("tel", "phone"), Map.entry("mob", "phone"), Map.entry("eml", "email"),
            Map.entry("mail", "email"), Map.entry("ref", "reference"), Map.entry("desc", "description"),
            Map.entry("dsc", "description"), Map.entry("pst", "posted"), Map.entry("post", "posted"),
            Map.entry("kyc", "kycstatus"));

    /** Splits a legacy or camelCase field name into canonical lowercase words. */
    public static List<String> fieldWords(String fieldName) {
        if (fieldName == null) {
            return List.of();
        }
        String spaced = fieldName.replaceAll("([a-z])([A-Z])", "$1 $2").replaceAll("[_\\-.]", " ");
        List<String> out = new ArrayList<>();
        for (String raw : spaced.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (raw.isBlank()) {
                continue;
            }
            out.add(ABBREVIATIONS.getOrDefault(raw, raw));
        }
        return out;
    }

    /** Canonical words of a field joined, e.g. CUST_DOB -> "customer dateofbirth". */
    public static String canonical(String fieldName) {
        return String.join(" ", fieldWords(fieldName));
    }

    /** Target data model: entity -> fields (name, type, required). */
    public record TargetField(String entity, String field, String type, boolean required) {
    }

    public static final List<TargetField> TARGET_SCHEMA = List.of(
            new TargetField("Customer", "customerNumber", "STRING", true),
            new TargetField("Customer", "firstName", "STRING", true),
            new TargetField("Customer", "lastName", "STRING", true),
            new TargetField("Customer", "email", "STRING", true),
            new TargetField("Customer", "phone", "STRING", false),
            new TargetField("Customer", "dateOfBirth", "DATE", false),
            new TargetField("Customer", "address", "STRING", false),
            new TargetField("Customer", "kycStatus", "ENUM", false),
            new TargetField("Account", "accountNumber", "STRING", true),
            new TargetField("Account", "customerNumber", "STRING", true),
            new TargetField("Account", "type", "ENUM", true),
            new TargetField("Account", "balance", "DECIMAL", true),
            new TargetField("Account", "currency", "STRING", true),
            new TargetField("Account", "status", "ENUM", true),
            new TargetField("Account", "openedOn", "DATE", false),
            new TargetField("Transaction", "transactionRef", "STRING", true),
            new TargetField("Transaction", "accountNumber", "STRING", true),
            new TargetField("Transaction", "type", "ENUM", true),
            new TargetField("Transaction", "amount", "DECIMAL", true),
            new TargetField("Transaction", "description", "STRING", false),
            new TargetField("Transaction", "postedAt", "TIMESTAMP", false),
            new TargetField("Loan", "loanNumber", "STRING", true),
            new TargetField("Loan", "customerNumber", "STRING", true),
            new TargetField("Loan", "type", "ENUM", true),
            new TargetField("Loan", "principalAmount", "DECIMAL", true),
            new TargetField("Loan", "interestRateAnnualPct", "DECIMAL", true),
            new TargetField("Loan", "termMonths", "INTEGER", true),
            new TargetField("Loan", "outstandingBalance", "DECIMAL", true));

    public static Set<String> targetEntities() {
        Set<String> out = new LinkedHashSet<>();
        TARGET_SCHEMA.forEach(f -> out.add(f.entity()));
        return out;
    }

    /** Requirement text term -> data entity it touches. */
    public static final Map<String, String> ENTITY_TERMS = Map.ofEntries(
            Map.entry("customer", "Customer"), Map.entry("client", "Customer"), Map.entry("kyc", "Customer"),
            Map.entry("onboarding", "Customer"), Map.entry("address", "Customer"), Map.entry("email", "Customer"),
            Map.entry("account", "Account"), Map.entry("savings", "Account"), Map.entry("balance", "Account"),
            Map.entry("overdraft", "Account"), Map.entry("interest", "Account"), Map.entry("deposit", "Account"),
            Map.entry("transaction", "Transaction"), Map.entry("payment", "Transaction"),
            Map.entry("transfer", "Transaction"), Map.entry("posting", "Transaction"), Map.entry("fee", "Transaction"),
            Map.entry("statement", "Transaction"), Map.entry("loan", "Loan"), Map.entry("lending", "Loan"),
            Map.entry("repayment", "Loan"), Map.entry("mortgage", "Loan"), Map.entry("credit", "Loan"));
}
