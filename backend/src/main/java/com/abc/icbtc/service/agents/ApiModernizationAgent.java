package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.ApiPlan;
import com.abc.icbtc.repository.ApiPlanRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * API Modernization Agent.
 *
 * <p>Deterministic and fully explainable: for each application it maps every
 * legacy interface (SOAP operation, batch file or screen) to a REST endpoint
 * design on the real core banking API built in the paths below
 * are the endpoints that actually exist (customers, accounts, transactions,
 * loans, banking summary), so a plan can be implemented as designed.
 *
 * <p>Every plan notes JWT authentication (a valid Bearer token is required
 * for all of them) and names its request/response fields. Applications
 * without a dedicated table fall back to their domain's table. Plans are
 * UNVERIFIED until a human approves them (see
 * {@link com.abc.icbtc.service.ApiPlanService}).
 */
@Service
public class ApiModernizationAgent implements Agent {

    public static final String AGENT_ID = "api-modernization";

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final ApiPlanRepository plans;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public ApiModernizationAgent(LegacyCodeAnalysisAgent analysisAgent,
                                 ApiPlanRepository plans,
                                 AgentRunService runService,
                                 ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.plans = plans;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "API Modernization Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        List<ApiPlan> created = generate(app);
        List<Long> ids = created.stream().map(ApiPlan::getId).toList();
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("planIds", ids);
        findings.put("planCount", created.size());
        String summary = "Designed " + created.size() + " REST endpoints for " + app.name()
                + " (all PENDING human approval)";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Designs and persists the endpoint plans for one application. */
    public List<ApiPlan> generate(ApplicationSummary app) {
        List<ApiPlan> created = new ArrayList<>();
        for (String[] row : tableFor(app)) {
            ApiPlan plan = new ApiPlan(app.name(), row[0], row[1], row[2], row[3]);
            populateTemplates(plan, app);
            created.add(plans.save(plan));
        }
        return created;
    }

    /**
     * Populates design artefacts for one plan: an
     * OpenAPI YAML fragment, a Spring Boot controller skeleton, a DTO
     * skeleton, a service interface, and backward-compatibility and
     * versioning notes. Every template is labelled as generated — a
     * starting point for a developer, not a validated design.
     */
    static void populateTemplates(ApiPlan plan, ApplicationSummary app) {
        String method = plan.getHttpMethod();
        String path = plan.getRestPath();
        String resource = resourceName(path);
        String controllerName = resource + "Controller";
        String serviceName = resource + "Service";
        String dtoName = resource + "Request";
        String responseName = resource + "Response";
        String header = "// Generated template — produced by the API Modernization Agent "
                + "(demo/mock). Verify before use.";
        String yamlHeader = "# Generated template — produced by the API Modernization Agent "
                + "(demo/mock). Verify before use.";

        plan.setOpenApiSpec(yamlHeader + "\nopenapi: 3.0.3\n"
                + "info:\n  title: ICBTC " + app.name() + " API (generated template)\n  version: 1.0.0\n"
                + "paths:\n  " + path + ":\n    " + method.toLowerCase() + ":\n"
                + "      summary: " + plan.getLegacyInterface() + "\n"
                + "      operationId: " + method.toLowerCase() + resource + "\n"
                + "      security:\n        - bearerAuth: []\n"
                + "      responses:\n        '200':\n          description: Success\n"
                + "        '400':\n          description: Validation failed\n"
                + "        '401':\n          description: Unauthenticated\n"
                + "        '403':\n          description: Forbidden\n"
                + "components:\n  securitySchemes:\n    bearerAuth:\n"
                + "      type: http\n      scheme: bearer\n      bearerFormat: JWT\n");

        plan.setControllerTemplate(header + "\n@RestController\n"
                + "@RequestMapping(\"" + basePath(path) + "\")\n"
                + "public class " + controllerName + " {\n\n"
                + "    private final " + serviceName + " service;\n\n"
                + "    public " + controllerName + "(" + serviceName + " service) {\n"
                + "        this.service = service;\n    }\n\n"
                + "    @" + methodAnnotation(method) + "(\"" + subPath(path) + "\")\n"
                + "    public ResponseEntity<" + responseName + "> " + methodName(method, resource) + "(\n"
                + "            @Valid @RequestBody " + dtoName + " request) {\n"
                + "        // TODO: delegate to " + serviceName + " and map the result.\n"
                + "        return ResponseEntity.ok(service." + methodName(method, resource) + "(request));\n"
                + "    }\n}\n");

        plan.setDtoTemplate(header + "\n/** Request DTO for " + method + " " + path + ". */\n"
                + "public record " + dtoName + "(\n"
                + "        // TODO: copy the request fields from the plan description.\n"
                + "        String placeholder) {\n}\n\n"
                + "/** Response DTO for " + method + " " + path + ". */\n"
                + "public record " + responseName + "(\n"
                + "        // TODO: copy the response fields from the plan description.\n"
                + "        String placeholder) {\n}\n");

        plan.setServiceInterfaceTemplate(header + "\n/** Service behind " + controllerName + ". */\n"
                + "public interface " + serviceName + " {\n\n"
                + "    " + responseName + " " + methodName(method, resource)
                + "(" + dtoName + " request);\n}\n");

        plan.setBackwardCompatNotes("Legacy interface \"" + plan.getLegacyInterface() + "\" stays "
                + "available until the cutover date agreed with its consumers; the new "
                + method + " " + path + " endpoint returns the same business outcome and fields, "
                + "so clients can migrate one at a time. No field is removed from the legacy "
                + "response until every consumer has moved; new fields are additive only.");
        plan.setVersioningNotes("Versioned under /api/v1. Breaking changes require a new major "
                + "version (/api/v2) with a deprecation notice and a migration window for the "
                + "v1 endpoint; additive changes (new optional fields, new endpoints) stay on "
                + "v1. The legacy " + plan.getLegacyInterface() + " is unversioned and is "
                + "retired, not versioned, once the cutover completes.");
    }

    /** Resource name derived from the REST path, e.g. "/api/v1/accounts/{id}/transactions" → "AccountTransactions". */
    static String resourceName(String restPath) {
        String[] parts = restPath.split("/");
        StringBuilder name = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank() || part.equals("api") || part.equals("v1")
                    || part.startsWith("{")) {
                continue;
            }
            name.append(Character.toUpperCase(part.charAt(0)));
            String singular = part.endsWith("s") && part.length() > 1
                    ? part.substring(1, part.length() - 1) : part.substring(1);
            name.append(singular);
        }
        return name.length() == 0 ? "Resource" : name.toString();
    }

    private static String basePath(String restPath) {
        int brace = restPath.indexOf('{');
        String base = brace >= 0 ? restPath.substring(0, brace) : restPath;
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static String subPath(String restPath) {
        int brace = restPath.indexOf('{');
        return brace >= 0 ? restPath.substring(brace) : "";
    }

    private static String methodAnnotation(String method) {
        return switch (method) {
            case "GET" -> "GetMapping";
            case "POST" -> "PostMapping";
            case "PUT" -> "PutMapping";
            case "DELETE" -> "DeleteMapping";
            default -> "RequestMapping";
        };
    }

    private static String methodName(String method, String resource) {
        String verb = switch (method) {
            case "GET" -> "get";
            case "POST" -> "create";
            case "PUT" -> "update";
            case "DELETE" -> "delete";
            default -> "handle";
        };
        return verb + resource;
    }

    /**
     * Endpoint table for the application. Columns: legacyInterface,
     * httpMethod, restPath, description (request/response fields + auth).
     */
    private String[][] tableFor(ApplicationSummary app) {
        return switch (app.name()) {
            case "Payment Engine" -> new String[][]{
                    {"SOAP SubmitPayment (PAY-001)",
                            "POST", "/api/v1/accounts/{id}/transactions",
                            "Replaces the SOAP payment submission. Request: {type: DEPOSIT|WITHDRAWAL|TRANSFER_OUT|PAYMENT, amount, description}. Response: Transaction {id, transactionRef, accountId, type, amount, status}. Auth: JWT Bearer required; overdrafts are rejected with 400."},
                    {"SOAP GetPaymentStatus (PAY-002)",
                            "GET", "/api/v1/accounts/{id}/transactions",
                            "Replaces the SOAP payment-status query. Response: paged list of Transaction {id, transactionRef, type, amount, status, createdAt}. Auth: JWT Bearer required."},
                    {"Batch payment file (PAY-BATCH)",
                            "POST", "/api/v1/accounts/{id}/transactions",
                            "Replaces the nightly batch payment file: each file line becomes one POST with {type, amount, description}; failed lines are reported per-line instead of failing the whole file. Auth: JWT Bearer required."},
            };
            case "Savings Account" -> new String[][]{
                    {"SOAP GetAccount (SAV-001)",
                            "GET", "/api/v1/accounts/{id}",
                            "Replaces the SOAP account lookup. Response: Account {id, accountNumber, customerId, type, currency, balance, status}. Auth: JWT Bearer required."},
                    {"Screen: account list (SAV-SCR-01)",
                            "GET", "/api/v1/accounts",
                            "Replaces the account-list screen. Response: paged list of Account. Auth: JWT Bearer required."},
                    {"SOAP CreateAccount (SAV-002)",
                            "POST", "/api/v1/accounts",
                            "Replaces the SOAP account creation. Request: {customerId, type: SAVINGS|CURRENT|FIXED_DEPOSIT, currency, initialBalance}. Response: Account {id, accountNumber, balance}. Auth: JWT Bearer required."},
            };
            case "Loan Management" -> new String[][]{
                    {"SOAP ApplyForLoan (LOAN-001)",
                            "POST", "/api/v1/loans",
                            "Replaces the SOAP loan application. Request: {customerId, accountId, type: PERSONAL|HOME|AUTO|BUSINESS, principalAmount, interestRateAnnualPct, termMonths}. Response: Loan {id, loanNumber, outstandingBalance, status}. Auth: JWT Bearer required."},
                    {"SOAP GetLoan (LOAN-002)",
                            "GET", "/api/v1/loans/{id}",
                            "Replaces the SOAP loan lookup. Response: Loan {id, loanNumber, customerId, type, principalAmount, outstandingBalance, status}. Auth: JWT Bearer required."},
                    {"Screen: loan list (LOAN-SCR-01)",
                            "GET", "/api/v1/loans",
                            "Replaces the loan-list screen. Response: paged list of Loan. Auth: JWT Bearer required."},
            };
            case "Customer Onboarding" -> new String[][]{
                    {"SOAP CreateCustomer (CUST-001)",
                            "POST", "/api/v1/customers",
                            "Replaces the SOAP customer creation. Request: {fullName, type: INDIVIDUAL|BUSINESS, dateOfBirth, email, phone}. Response: Customer {id, customerNumber, fullName, status}. Auth: JWT Bearer required."},
                    {"Screen: customer search (CUST-SCR-01)",
                            "GET", "/api/v1/customers",
                            "Replaces the customer-search screen. Response: paged list of Customer. Auth: JWT Bearer required."},
                    {"SOAP GetCustomerAccounts (CUST-002)",
                            "GET", "/api/v1/customers/{id}/accounts",
                            "Replaces the SOAP customer-accounts lookup. Response: list of Account {id, accountNumber, type, balance, status}. Auth: JWT Bearer required."},
            };
            case "Core Ledger" -> new String[][]{
                    {"Batch ledger posting (LED-BATCH)",
                            "POST", "/api/v1/accounts/{id}/transactions",
                            "Replaces the COBOL ledger posting batch: each posting becomes one POST with {type, amount, description}; the balance change is transactional with the record. Auth: JWT Bearer required."},
                    {"Screen: banking summary (LED-SCR-01)",
                            "GET", "/api/v1/banking/summary",
                            "Replaces the ledger summary screen. Response: {totalCustomers, totalAccounts, totalActiveBalances, totalLoans, totalActiveLoanOutstanding, totalTransactions}. Auth: JWT Bearer required."},
            };
            default -> domainTable(app.domain());
        };
    }

    /** Fallback table for applications without a dedicated table. */
    private String[][] domainTable(String domain) {
        return switch (domain) {
            case "Accounts" -> new String[][]{
                    {"SOAP GetAccount (ACC-001)",
                            "GET", "/api/v1/accounts/{id}",
                            "Replaces the SOAP account lookup. Response: Account {id, accountNumber, customerId, type, currency, balance, status}. Auth: JWT Bearer required."},
                    {"Screen: account list (ACC-SCR-01)",
                            "GET", "/api/v1/accounts",
                            "Replaces the account-list screen. Response: paged list of Account. Auth: JWT Bearer required."},
            };
            case "Payments" -> new String[][]{
                    {"SOAP SubmitPayment (PAY-001)",
                            "POST", "/api/v1/accounts/{id}/transactions",
                            "Replaces the SOAP payment submission. Request: {type, amount, description}. Response: Transaction {id, transactionRef, type, amount, status}. Auth: JWT Bearer required; overdrafts are rejected with 400."},
                    {"SOAP GetPaymentStatus (PAY-002)",
                            "GET", "/api/v1/accounts/{id}/transactions",
                            "Replaces the SOAP payment-status query. Response: paged list of Transaction. Auth: JWT Bearer required."},
            };
            case "Lending" -> new String[][]{
                    {"SOAP ApplyForLoan (LOAN-001)",
                            "POST", "/api/v1/loans",
                            "Replaces the SOAP loan application. Request: {customerId, accountId, type, principalAmount, interestRateAnnualPct, termMonths}. Response: Loan {id, loanNumber, outstandingBalance, status}. Auth: JWT Bearer required."},
                    {"SOAP GetLoan (LOAN-002)",
                            "GET", "/api/v1/loans/{id}",
                            "Replaces the SOAP loan lookup. Response: Loan {id, loanNumber, customerId, type, principalAmount, outstandingBalance, status}. Auth: JWT Bearer required."},
            };
            case "Customer" -> new String[][]{
                    {"SOAP CreateCustomer (CUST-001)",
                            "POST", "/api/v1/customers",
                            "Replaces the SOAP customer creation. Request: {fullName, type, dateOfBirth, email, phone}. Response: Customer {id, customerNumber, fullName, status}. Auth: JWT Bearer required."},
                    {"Screen: customer search (CUST-SCR-01)",
                            "GET", "/api/v1/customers",
                            "Replaces the customer-search screen. Response: paged list of Customer. Auth: JWT Bearer required."},
            };
            case "Operations" -> new String[][]{
                    {"Batch reconciliation file (OPS-BATCH)",
                            "POST", "/api/v1/accounts/{id}/transactions",
                            "Replaces the nightly reconciliation file: each line becomes one POST with {type, amount, description}. Auth: JWT Bearer required."},
                    {"Screen: banking summary (OPS-SCR-01)",
                            "GET", "/api/v1/banking/summary",
                            "Replaces the operations summary screen. Response: {totalCustomers, totalAccounts, totalActiveBalances, totalLoans, totalActiveLoanOutstanding, totalTransactions}. Auth: JWT Bearer required."},
            };
            default -> new String[][]{ // Channels and anything else
                    {"Screen: account list (CH-SCR-01)",
                            "GET", "/api/v1/accounts",
                            "Replaces the account-list screen. Response: paged list of Account. Auth: JWT Bearer required."},
                    {"Screen: customer search (CH-SCR-02)",
                            "GET", "/api/v1/customers",
                            "Replaces the customer-search screen. Response: paged list of Customer. Auth: JWT Bearer required."},
            };
        };
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise API plan findings", ex);
        }
    }
}
