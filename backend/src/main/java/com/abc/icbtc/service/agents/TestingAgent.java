package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Testing Agent.
 *
 * <p>Deterministic and fully explainable: for each application it generates
 * a test-case suite derived from the real domain rules
 * and the security rules from happy-path, validation,
 * authorization (SECURITY) and boundary cases. Every case names concrete
 * steps and the exact expected result, so a human reviewer can execute it
 * as written.
 *
 * <h2>The suite (same shape for every application)</h2>
 * <ol>
 *   <li>UNIT — deposit increases the account balance (happy path).</li>
 *   <li>INTEGRATION — a deposit followed by a withdrawal leaves the
 *       balance moved by the net amount.</li>
 *   <li>BOUNDARY — a withdrawal above the balance is rejected with 400
 *       and the balance is unchanged (the overdraft rule).</li>
 *   <li>SECURITY — an unauthenticated request returns 401.</li>
 *   <li>SECURITY — a BUSINESS_ANALYST cannot approve a recommendation
 *       (403).</li>
 *   <li>UNIT — a blank knowledge question is rejected with 400.</li>
 * </ol>
 * Plus one extra case when the legacy analysis found a SOAP endpoint
 * (the replacement REST endpoint must accept the same payload) and one
 * when it found COBOL (batch output must match row-for-row).
 *
 * <h2>Overdraft suite</h2>
 * <p>Every application also gets all ten overdraft scenarios for
 * requirement OVERDRAFT-001, spread across all nine test types
 * (FUNCTIONAL, NEGATIVE, BOUNDARY, INTEGRATION, REGRESSION,
 * DATA_MIGRATION, API, PERFORMANCE, SECURITY): sufficient funds,
 * insufficient funds, zero amount, negative amount, duplicate
 * submission, concurrent withdrawals, invalid account, network failure,
 * timeout, and retry-after-timeout. Each overdraft case carries a JUnit
 * test-method skeleton, REST-assured-style API automation steps, a SQL
 * validation query and a coverage note — all clearly labelled as
 * generated templates, to be verified by a human before use. Cases are
 * UNVERIFIED until a human approves them (see
 * {@link com.abc.icbtc.service.TestCaseService}).
 */
@Service
public class TestingAgent implements Agent {

    public static final String AGENT_ID = "testing";

    /** Requirement the overdraft suite traces to. */
    public static final String OVERDRAFT_REQUIREMENT_REF = "OVERDRAFT-001";

    private static final String TEMPLATE_HEADER =
            "// Generated template — produced by the Testing Agent (demo/mock). "
                    + "Verify before use; it is a starting point, not a validated test.";

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final TestCaseRepository testCases;
    private final AgentRunService runService;
    private final ObjectMapper objectMapper;

    public TestingAgent(LegacyCodeAnalysisAgent analysisAgent,
                        TestCaseRepository testCases,
                        AgentRunService runService,
                        ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.testCases = testCases;
        this.runService = runService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String agentId() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return "Testing Agent";
    }

    @Override
    public AgentRun execute(String applicationName, String requestedBy) {
        ApplicationSummary app = analysisAgent.resolve(applicationName);
        AgentRun run = runService.start(AGENT_ID, "APPLICATION", app.id(), app.name(), requestedBy);
        List<TestCase> created = generate(app);
        List<Long> ids = created.stream().map(TestCase::getId).toList();
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("testCaseIds", ids);
        findings.put("testCaseCount", created.size());
        String summary = "Generated " + created.size() + " test cases for " + app.name()
                + " (all PENDING human approval)";
        return runService.complete(run, summary, toJson(findings));
    }

    /** Generates and persists the test-case suite for one application. */
    public List<TestCase> generate(ApplicationSummary app) {
        AnalysisResult analysis = analysisAgent.analyze(app);
        String name = app.name();
        List<TestCase> created = new ArrayList<>();
        created.add(save(name, "Deposit increases the account balance",
                TestCase.TestCategory.UNIT,
                "1. Log in as admin. 2. GET /api/v1/accounts/1 and note the balance. "
                        + "3. POST /api/v1/accounts/1/transactions {type: DEPOSIT, amount: 100}.",
                "201 with a COMPLETED transaction; GET /api/v1/accounts/1 shows the balance up by exactly 100.",
                "testDepositIncreasesBalance",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"DEPOSIT\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(201).body(\"status\", equalTo(\"COMPLETED\"));",
                "SELECT balance FROM accounts WHERE id = 1; -- expect starting balance + 100"));
        created.add(save(name, "Deposit then withdrawal moves the balance by the net amount",
                TestCase.TestCategory.INTEGRATION,
                "1. Log in as admin. 2. Deposit 100 into account 1. 3. Withdraw 40 from account 1. "
                        + "4. GET /api/v1/accounts/1.",
                "Both posts return 201; the final balance is the starting balance + 60.",
                "testDepositThenWithdrawalMovesBalanceByNetAmount",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"DEPOSIT\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);\n"
                        + "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 40))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
                "SELECT balance FROM accounts WHERE id = 1; -- expect starting balance + 60"));
        created.add(save(name, "Overdraft withdrawal is rejected and the balance is unchanged",
                TestCase.TestCategory.BOUNDARY,
                "1. Log in as admin. 2. Note the balance of account 1. "
                        + "3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 999999}. "
                        + "4. GET /api/v1/accounts/1.",
                "The withdrawal returns 400 with an insufficient-funds error; the balance is unchanged.",
                "testOverdraftWithdrawalRejectedBalanceUnchanged",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 999999))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(400);",
                "SELECT balance FROM accounts WHERE id = 1; -- expect unchanged"));
        created.add(save(name, "Unauthenticated request is rejected",
                TestCase.TestCategory.SECURITY,
                "1. GET /api/v1/dashboard/summary with no Authorization header.",
                "401 with the structured ApiError body; no data is returned.",
                "testUnauthenticatedRequestRejected",
                "given().when().get(\"/api/v1/dashboard/summary\").then().statusCode(401);",
                "SELECT COUNT(*) FROM audit_events WHERE action = 'LOGIN' AND username = 'anonymous'; -- expect 0"));
        created.add(save(name, "Analyst cannot approve a recommendation",
                TestCase.TestCategory.SECURITY,
                "1. Log in as analyst@abcbank.demo. 2. POST /api/v1/recommendations/{id}/approve "
                        + "for a PENDING recommendation.",
                "403 with the ApiError body (\"Forbidden\"); the recommendation stays PENDING. "
                        + "Must be checked live, not only in MockMvc.",
                "testAnalystCannotApproveRecommendation",
                "given().auth().oauth2(analystToken)\n"
                        + "    .when().post(\"/api/v1/recommendations/{id}/approve\")\n"
                        + "    .then().statusCode(403);",
                "SELECT status FROM recommendations WHERE id = {id}; -- expect PENDING"));
        created.add(save(name, "Blank knowledge question is rejected",
                TestCase.TestCategory.UNIT,
                "1. Log in as admin. 2. POST /api/v1/knowledge/ask {question: \"\"}.",
                "400 with a validation error; no KNOWLEDGE_ASK audit event is written.",
                "testBlankKnowledgeQuestionRejected",
                "given().auth().oauth2(token).contentType(JSON).body(Map.of(\"question\", \"\"))\n"
                        + "    .when().post(\"/api/v1/knowledge/ask\").then().statusCode(400);",
                "SELECT COUNT(*) FROM ask_records WHERE question = ''; -- expect 0"));
        if (analysis.patterns().contains("soap-endpoint")) {
            created.add(save(name, "Replacement REST endpoint accepts the legacy SOAP payload",
                    TestCase.TestCategory.INTEGRATION,
                    "1. Take one recorded SOAP request for " + name + ". 2. Translate it to the "
                            + "equivalent REST call from the approved API plan. 3. Compare the responses field by field.",
                    "The REST response carries the same business outcome and fields as the SOAP response.",
                    "testReplacementRestAcceptsLegacySoapPayload",
                    "// Translate one recorded SOAP request to the equivalent REST call (see API plan)\n"
                            + "given().auth().oauth2(token).contentType(JSON).body(restPayload)\n"
                            + "    .when().post(restPath).then().statusCode(201);",
                    "-- Compare the REST response field by field with the recorded SOAP response."));
        }
        if (analysis.languages().contains("COBOL")) {
            created.add(save(name, "COBOL batch output matches the new batch output row-for-row",
                    TestCase.TestCategory.INTEGRATION,
                    "1. Run the legacy COBOL batch on the seeded data and capture its output. "
                            + "2. Run the replacement batch on the same data. 3. Diff the outputs.",
                    "Zero differences; every row, total and status code matches.",
                    "testCobolBatchOutputMatchesRowForRow",
                    "// Batch comparison is a file diff, not an API call: run both batches on the seeded data and diff.",
                    "-- Compare batch output totals against the seeded transactions."));
        }
        addOverdraftCases(name, created);
        return created;
    }

    /**
     * All ten overdraft scenarios for requirement OVERDRAFT-001
     * The categories cover all nine test types; NEGATIVE is used
     * twice (zero and negative amounts). The duplicate-submission case
     * documents the current behaviour honestly: the API has no
     * idempotency key, so a duplicate posts twice — the case records
     * that gap rather than asserting protection that does not exist.
     */
    private void addOverdraftCases(String applicationName, List<TestCase> created) {
        created.add(overdraft(applicationName,
                "Overdraft: withdrawal within the available balance succeeds",
                TestCase.TestCategory.FUNCTIONAL,
                "1. Log in as admin. 2. GET /api/v1/accounts/1 and note the balance. "
                        + "3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 500} "
                        + "where the balance is at least 500. 4. GET /api/v1/accounts/1.",
                "201 with a COMPLETED transaction; the balance is down by exactly 500.",
                "testOverdraftSufficientFundsWithdraws",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 500))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(201).body(\"status\", equalTo(\"COMPLETED\"));",
                "SELECT balance, available_balance FROM accounts WHERE id = 1; -- expect starting balance - 500",
                "Happy path: a withdrawal inside the available balance succeeds."));
        created.add(overdraft(applicationName,
                "Overdraft: withdrawal above the available balance is rejected",
                TestCase.TestCategory.BOUNDARY,
                "1. Log in as admin. 2. Note the balance of account 1. "
                        + "3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: balance + 1}. "
                        + "4. GET /api/v1/accounts/1.",
                "400 with an insufficient-funds error; the balance and available balance are unchanged.",
                "testOverdraftInsufficientFundsRejected",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", balance + 1))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(400);",
                "SELECT balance, available_balance FROM accounts WHERE id = 1; -- expect unchanged",
                "Boundary: withdrawing one unit more than the available balance is rejected."));
        created.add(overdraft(applicationName,
                "Overdraft: zero-amount withdrawal is rejected",
                TestCase.TestCategory.NEGATIVE,
                "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions "
                        + "{type: WITHDRAWAL, amount: 0}.",
                "400 with a validation error (amount must be greater than zero); no transaction is created.",
                "testOverdraftZeroAmountRejected",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 0))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(400);",
                "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND amount = 0; -- expect 0",
                "Negative: a zero-amount withdrawal is not a valid posting."));
        created.add(overdraft(applicationName,
                "Overdraft: negative-amount withdrawal is rejected",
                TestCase.TestCategory.NEGATIVE,
                "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions "
                        + "{type: WITHDRAWAL, amount: -50}.",
                "400 with a validation error (amount must be greater than zero); no transaction is created "
                        + "and the balance is unchanged.",
                "testOverdraftNegativeAmountRejected",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", -50))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\")\n"
                        + "    .then().statusCode(400);",
                "SELECT balance FROM accounts WHERE id = 1; -- expect unchanged",
                "Negative: a negative amount must never increase the balance."));
        created.add(overdraft(applicationName,
                "Overdraft: duplicate withdrawal submission is visible, not silently merged",
                TestCase.TestCategory.INTEGRATION,
                "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions "
                        + "{type: WITHDRAWAL, amount: 100} twice with the same client reference. "
                        + "3. GET /api/v1/accounts/1/transactions.",
                "Both submissions return 201 and two transactions exist: the API has no idempotency key, "
                        + "so duplicate protection is a known gap to fix before go-live — the case records it.",
                "testOverdraftDuplicateSubmissionVisible",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);\n"
                        + "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
                "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 2 until idempotency lands",
                "Integration: a duplicate submission is not silently merged (known idempotency gap)."));
        created.add(overdraft(applicationName,
                "Overdraft: concurrent withdrawals never overdraw the account",
                TestCase.TestCategory.PERFORMANCE,
                "1. Log in as admin. 2. Note the balance B of account 1. "
                        + "3. Fire two WITHDRAWAL requests of B each at the same time. "
                        + "4. GET /api/v1/accounts/1.",
                "The balance never goes below zero: at most one withdrawal succeeds and the other is "
                        + "rejected with 400.",
                "testOverdraftConcurrentWithdrawalsNeverOverdraw",
                "// Fire two identical withdrawal requests concurrently (e.g. with an ExecutorService)\n"
                        + "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", balance))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\");",
                "SELECT balance FROM accounts WHERE id = 1; -- expect >= 0 and at most one withdrawal of the full balance",
                "Performance / concurrency: simultaneous withdrawals cannot drive the balance negative."));
        created.add(overdraft(applicationName,
                "Overdraft: withdrawal on a non-existent account returns 404",
                TestCase.TestCategory.SECURITY,
                "1. Log in as admin. 2. POST /api/v1/accounts/999999/transactions "
                        + "{type: WITHDRAWAL, amount: 100}.",
                "404 with the structured ApiError body; no transaction is created and no account data leaks.",
                "testOverdraftInvalidAccountReturns404",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/999999/transactions\")\n"
                        + "    .then().statusCode(404);",
                "SELECT COUNT(*) FROM transactions WHERE account_id = 999999; -- expect 0",
                "Security: an invalid account id reveals nothing and creates nothing."));
        created.add(overdraft(applicationName,
                "Overdraft: network failure mid-post leaves no orphan posting",
                TestCase.TestCategory.DATA_MIGRATION,
                "1. Log in as admin. 2. Note the balance of account 1. 3. Drop the response of a "
                        + "WITHDRAWAL post (simulated network failure). "
                        + "4. Reconcile: GET /api/v1/banking/reconciliation and the account's transactions.",
                "Reconciliation shows no orphan posting: the withdrawal posted exactly once or not at all, "
                        + "and the balance matches the transaction log.",
                "testOverdraftNetworkFailureLeavesNoOrphanPosting",
                "// Drop the response (e.g. with a proxy fault) and then reconcile:\n"
                        + "given().auth().oauth2(token).when().get(\"/api/v1/banking/reconciliation\")\n"
                        + "    .then().statusCode(200);",
                "SELECT balance FROM accounts WHERE id = 1; -- must equal the signed sum of its COMPLETED transactions plus opening balance",
                "Data integrity: a failed post must not leave the ledger and the log out of step."));
        created.add(overdraft(applicationName,
                "Overdraft: timed-out withdrawal posts nothing partial",
                TestCase.TestCategory.API,
                "1. Log in as admin. 2. POST a WITHDRAWAL with a short client timeout. "
                        + "3. After the timeout, GET /api/v1/accounts/1/transactions.",
                "Either exactly one COMPLETED withdrawal exists or none does — never a partial posting.",
                "testOverdraftTimeoutPostsNothingPartial",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\"); // client times out",
                "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 0 or 1, never a partial row",
                "API: a client-side timeout must not leave a partial posting behind."));
        created.add(overdraft(applicationName,
                "Overdraft: retry after a timeout posts exactly once",
                TestCase.TestCategory.REGRESSION,
                "1. Log in as admin. 2. POST a WITHDRAWAL that times out client-side. "
                        + "3. Retry the identical withdrawal once. 4. GET /api/v1/accounts/1/transactions.",
                "Exactly one withdrawal exists in the log (regression test for the double-post defect); "
                        + "the retry is recognised as the same posting or the second attempt is rejected.",
                "testOverdraftRetryAfterTimeoutPostsOnce",
                "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\"); // times out\n"
                        + "given().auth().oauth2(token).contentType(JSON)\n"
                        + "    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n"
                        + "    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
                "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 1 after the retry",
                "Regression: retrying a timed-out withdrawal must not double-post."));
    }

    private TestCase overdraft(String applicationName, String name, TestCase.TestCategory category,
                               String steps, String expectedResult, String junitMethod,
                               String apiSteps, String sql, String coverageNote) {
        return testCases.save(new TestCase(applicationName, name, category, steps, expectedResult,
                junitTemplate(junitMethod, expectedResult), apiTemplate(apiSteps),
                sql, OVERDRAFT_REQUIREMENT_REF, coverageNote));
    }

    private TestCase save(String applicationName, String name, TestCase.TestCategory category,
                          String steps, String expectedResult, String junitMethod,
                          String apiSteps, String sql) {
        return testCases.save(new TestCase(applicationName, name, category, steps, expectedResult,
                junitTemplate(junitMethod, expectedResult), apiTemplate(apiSteps), sql, null,
                "Covers the " + category.name().toLowerCase() + " behaviour: " + name + "."));
    }

    private String junitTemplate(String method, String expectedResult) {
        return TEMPLATE_HEADER + "\n@Test\nvoid " + method + "() {\n"
                + "    // Given: the preconditions in the test-case steps.\n"
                + "    // When: execute the steps.\n"
                + "    // Then: " + expectedResult + "\n"
                + "    // TODO: fill in the Given/When/Then with the real fixture data.\n"
                + "}";
    }

    private String apiTemplate(String apiSteps) {
        return TEMPLATE_HEADER + "\n" + apiSteps;
    }

    private String toJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise testing findings", ex);
        }
    }
}
