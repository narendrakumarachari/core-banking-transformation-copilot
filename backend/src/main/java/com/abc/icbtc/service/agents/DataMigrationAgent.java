package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Data Migration Agent.
 *
 * <p>Deterministic and fully explainable: for each application it emits the
 * field mappings from the legacy source to the core banking target entities
 * (Customer, Account, Transaction, Loan), using the field-mapping guide in
 * the knowledge base (CUST_ACCT -&gt; account, CUST_NAME -&gt;
 * customer.fullName, CUST_DOB -&gt; customer.dateOfBirth, ACCT_BAL -&gt;
 * account.balance, ACCT_CURR -&gt; account.currency) plus the domain rules
 * from Phases 3–5.
 *
 * <h2>Mapping tables</h2>
 * <p>Applications with a dedicated table: Savings Account, Payment Engine,
 * Loan Management, Customer Onboarding. The rest fall back to their
 * domain's table (Accounts, Payments, Lending, Customer, Operations,
 * Channels). Every mapping carries a transformation and a confidence:
 * DIRECT_COPY 0.95, TYPE_CONVERSION 0.85, LOOKUP 0.80.
 *
 * <h2>Transformations</h2>
 * <ul>
 *   <li>DIRECT_COPY — the value moves as-is.</li>
 *   <li>TYPE_CONVERSION — format changes: legacy amounts are integer cents
 *       and must be divided by 100; legacy dates are YYYYMMDD strings and
 *       must become ISO dates.</li>
 *   <li>LOOKUP — the value is translated through a table: legacy status
 *       codes A/D/C mean ACTIVE/DORMANT/CLOSED; legacy type codes map to
 *       the target enum. Records whose code is not in the table are
 *       quarantined for manual review.</li>
 * </ul>
 * Mappings are UNVERIFIED until a human approves them (see
 * {@link com.abc.icbtc.service.MigrationMappingService}).
 */
@Service
public class DataMigrationAgent implements Agent {

    public static final String AGENT_ID = "data-migration";

    private static final BigDecimal DIRECT = new BigDecimal("0.95");
    private static final BigDecimal CONVERT = new BigDecimal("0.85");
    private static final BigDecimal LOOKUP = new BigDecimal("0.80");

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final MigrationMappingRepository mappings;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public DataMigrationAgent(LegacyCodeAnalysisAgent analysisAgent,
                              MigrationMappingRepository mappings,
                              AgentRunService runService,
                              ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.mappings = mappings;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Data Migration Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        List<MigrationMapping> created = generate(app);
        List<Long> ids = created.stream().map(MigrationMapping::getId).toList();
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("mappingIds", ids);
        findings.put("mappingCount", created.size());
        String summary = "Proposed " + created.size() + " field mappings for " + app.name()
                + " (all PENDING human approval)";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Proposes and persists the mappings for one application. */
    public List<MigrationMapping> generate(ApplicationSummary app) {
        List<MigrationMapping> created = new ArrayList<>();
        for (String[] row : tableFor(app)) {
            MigrationMapping mapping = new MigrationMapping(app.name(), row[0], row[1], row[2],
                    row[3], new BigDecimal(row[4]));
            // New mappings are AI_SUGGESTED (the entity default).
            mapping.setSourceType(sourceTypeFor(row[0]));
            mapping.setTargetType(targetTypeFor(row[1], row[2]));
            mapping.setAiExplanation("Rule-generated mapping (mapping-table rules v1): " + row[3] + ". Source type "
                    + mapping.getSourceType() + " maps to target type " + mapping.getTargetType()
                    + " with confidence " + row[4]
                    + ". Review the transformation before approving.");
            created.add(mappings.save(mapping));
        }
        return created;
    }

    /**
     * Legacy source data type, derived deterministically from the field
     * name: amounts are integer cents, dates are
     * YYYYMMDD strings, status/type fields are short codes.
     */
    static String sourceTypeFor(String sourceField) {
        String field = sourceField.toUpperCase();
        if (field.endsWith("_BAL") || field.endsWith("_AMT") || field.endsWith("_PRIN")) {
            return "INTEGER (cents)";
        }
        if (field.endsWith("_DATE") || field.endsWith("_DOB")) {
            return "CHAR(8) YYYYMMDD";
        }
        if (field.endsWith("_STATUS") || field.endsWith("_TYPE")) {
            return "CHAR(2) code";
        }
        if (field.endsWith("_CURR")) {
            return "CHAR(3) ISO code";
        }
        if (field.endsWith("_RATE")) {
            return "DECIMAL(5,2)";
        }
        if (field.endsWith("_TERM")) {
            return "INTEGER (months)";
        }
        if (field.endsWith("_ID") || field.endsWith("_ACCT") || field.endsWith("_NO")) {
            return "CHAR(20)";
        }
        if (field.endsWith("_NAME")) {
            return "CHAR(60)";
        }
        return "CHAR(60)";
    }

    /**
     * Target data type, derived deterministically from the target field.
     */
    static String targetTypeFor(String targetEntity, String targetField) {
        String field = targetField;
        if (field.equals("balance") || field.equals("amount")
                || field.equals("principalAmount") || field.equals("outstandingBalance")) {
            return "DECIMAL(19,2)";
        }
        if (field.equals("dateOfBirth")) {
            return "DATE";
        }
        if (field.equals("createdAt")) {
            return "TIMESTAMP";
        }
        if (field.equals("status") || field.equals("type")) {
            return "VARCHAR(20) enum";
        }
        if (field.equals("accountNumber") || field.equals("loanNumber")
                || field.equals("account.accountNumber")) {
            return "VARCHAR(20)";
        }
        if (field.equals("fullName")) {
            return "VARCHAR(160)";
        }
        if (field.equals("id") || field.equals("customer.id")) {
            return "BIGINT";
        }
        if (field.equals("interestRateAnnualPct")) {
            return "DECIMAL(5,2)";
        }
        if (field.equals("termMonths")) {
            return "INTEGER";
        }
        if (field.equals("currency")) {
            return "CHAR(3)";
        }
        return "VARCHAR(60)";
    }

    /**
     * Mapping table for the application. Columns: sourceField, targetEntity,
     * targetField, transformation note, confidence.
     */
    private String[][] tableFor(ApplicationSummary app) {
        return switch (app.name()) {
            case "Savings Account" -> new String[][]{
                    {"CUST_ID", "Customer", "id",
                            "LOOKUP: resolve the customer by legacy id before linking the account", "0.80"},
                    {"CUST_ACCT", "Account", "accountNumber",
                            "DIRECT_COPY: legacy customer account number is the new account number", "0.95"},
                    {"ACCT_BAL", "Account", "balance",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"ACCT_CURR", "Account", "currency",
                            "DIRECT_COPY: ISO currency code is kept as-is", "0.95"},
                    {"CUST_NAME", "Customer", "fullName",
                            "DIRECT_COPY: legacy customer name", "0.95"},
                    {"ACCT_STATUS", "Account", "status",
                            "LOOKUP: status codes A=ACTIVE, D=DORMANT, C=CLOSED; unknown codes quarantined", "0.80"},
            };
            case "Payment Engine" -> new String[][]{
                    {"TXN_ID", "Transaction", "id",
                            "LOOKUP: legacy transaction id becomes the transaction reference", "0.80"},
                    {"TXN_AMT", "Transaction", "amount",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"TXN_DATE", "Transaction", "createdAt",
                            "TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO timestamp", "0.85"},
                    {"ACCT_NO", "Transaction", "account.accountNumber",
                            "LOOKUP: resolve the account by legacy account number", "0.80"},
                    {"TXN_TYPE", "Transaction", "type",
                            "LOOKUP: D=DEPOSIT, W=WITHDRAWAL, T=TRANSFER, P=PAYMENT; unknown codes quarantined", "0.80"},
                    {"TXN_STATUS", "Transaction", "status",
                            "LOOKUP: C=COMPLETED, P=PENDING, F=FAILED; unknown codes quarantined", "0.80"},
            };
            case "Loan Management" -> new String[][]{
                    {"LOAN_ID", "Loan", "id",
                            "LOOKUP: legacy loan id becomes the loan number", "0.80"},
                    {"LOAN_PRIN", "Loan", "principalAmount",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"LOAN_RATE", "Loan", "interestRateAnnualPct",
                            "DIRECT_COPY: annual rate in percent", "0.95"},
                    {"LOAN_TERM", "Loan", "termMonths",
                            "DIRECT_COPY: term in months", "0.95"},
                    {"CUST_ID", "Loan", "customer.id",
                            "LOOKUP: resolve the customer by legacy id", "0.80"},
                    {"ACCT_NO", "Loan", "account.accountNumber",
                            "LOOKUP: resolve the disbursal account by legacy account number", "0.80"},
            };
            case "Customer Onboarding" -> new String[][]{
                    {"CUST_ID", "Customer", "id",
                            "LOOKUP: legacy customer id becomes the customer reference", "0.80"},
                    {"CUST_NAME", "Customer", "fullName",
                            "DIRECT_COPY: legacy customer name", "0.95"},
                    {"CUST_DOB", "Customer", "dateOfBirth",
                            "TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO date", "0.85"},
                    {"CUST_TYPE", "Customer", "type",
                            "LOOKUP: I=INDIVIDUAL, B=BUSINESS; unknown codes quarantined", "0.80"},
                    {"CUST_STATUS", "Customer", "status",
                            "LOOKUP: status codes A=ACTIVE, I=INACTIVE, C=CLOSED; unknown codes quarantined", "0.80"},
            };
            default -> domainTable(app.domain());
        };
    }

    /** Fallback table for applications without a dedicated table. */
    private String[][] domainTable(String domain) {
        return switch (domain) {
            case "Accounts" -> new String[][]{
                    {"CUST_ACCT", "Account", "accountNumber",
                            "DIRECT_COPY: legacy customer account number is the new account number", "0.95"},
                    {"ACCT_BAL", "Account", "balance",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"ACCT_CURR", "Account", "currency",
                            "DIRECT_COPY: ISO currency code is kept as-is", "0.95"},
                    {"ACCT_STATUS", "Account", "status",
                            "LOOKUP: status codes A=ACTIVE, D=DORMANT, C=CLOSED; unknown codes quarantined", "0.80"},
            };
            case "Payments" -> new String[][]{
                    {"TXN_ID", "Transaction", "id",
                            "LOOKUP: legacy transaction id becomes the transaction reference", "0.80"},
                    {"TXN_AMT", "Transaction", "amount",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"ACCT_NO", "Transaction", "account.accountNumber",
                            "LOOKUP: resolve the account by legacy account number", "0.80"},
                    {"TXN_TYPE", "Transaction", "type",
                            "LOOKUP: D=DEPOSIT, W=WITHDRAWAL, T=TRANSFER, P=PAYMENT; unknown codes quarantined", "0.80"},
            };
            case "Lending" -> new String[][]{
                    {"LOAN_ID", "Loan", "id",
                            "LOOKUP: legacy loan id becomes the loan number", "0.80"},
                    {"LOAN_PRIN", "Loan", "principalAmount",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"CUST_ID", "Loan", "customer.id",
                            "LOOKUP: resolve the customer by legacy id", "0.80"},
            };
            case "Customer" -> new String[][]{
                    {"CUST_ID", "Customer", "id",
                            "LOOKUP: legacy customer id becomes the customer reference", "0.80"},
                    {"CUST_NAME", "Customer", "fullName",
                            "DIRECT_COPY: legacy customer name", "0.95"},
                    {"CUST_DOB", "Customer", "dateOfBirth",
                            "TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO date", "0.85"},
            };
            case "Operations" -> new String[][]{
                    {"BATCH_ID", "Transaction", "id",
                            "LOOKUP: legacy batch id becomes the transaction reference", "0.80"},
                    {"BATCH_AMT", "Transaction", "amount",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
                    {"BATCH_DATE", "Transaction", "createdAt",
                            "TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO timestamp", "0.85"},
                    {"ACCT_NO", "Transaction", "account.accountNumber",
                            "LOOKUP: resolve the account by legacy account number", "0.80"},
            };
            default -> new String[][]{ // Channels and anything else: core account + customer set
                    {"CUST_ACCT", "Account", "accountNumber",
                            "DIRECT_COPY: legacy customer account number is the new account number", "0.95"},
                    {"CUST_NAME", "Customer", "fullName",
                            "DIRECT_COPY: legacy customer name", "0.95"},
                    {"ACCT_BAL", "Account", "balance",
                            "TYPE_CONVERSION: legacy amount is integer cents, divide by 100", "0.85"},
            };
        };
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise migration findings", ex);
        }
    }
}
