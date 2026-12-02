package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abc.icbtc.service.agents.ModernizationRecommendationAgent;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * feature depth — per-risk records, the 13-item
 * readiness checklist, testing depth, recommendation depth, migration
 * depth, API modernization depth, domain depth, legacy-analysis depth,
 * and least privilege + full audit. Runs on the default (H2) profile
 * with the seeded demo data. Each test runs in a transaction that rolls
 * back.
 *
 * <p>Note: role-denied status codes are also verified live with curl
 * after the build (MockMvc does not perform the error dispatch that the
 * live server does — a 403 under MockMvc was once a 401 live).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FeatureDepthIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ModernizationRecommendationAgent recommendationAgent;

    private String loginAs(String username) throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("username", username, "password", demoPassword));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    private JsonNode runAgent(String token, String path, String applicationName) throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", applicationName));
        MvcResult result = mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getJson(String token, String url) throws Exception {
        MvcResult result = mockMvc.perform(get(url)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    /**
     * GET with query parameters passed via {@code.param()} (NOT embedded as
     * {@code %20} in the URL string): MockMvc does not URL-decode an
     * embedded query string the way a live server does, so a filter value
     * with a space (e.g. "Payment Engine") arrives literally as
     * "Payment%20Engine" and matches nothing. Every filtered GET in this
     * class must go through this helper.
     */
    private JsonNode getJson(String token, String url, String... params) throws Exception {
        var request = get(url).header("Authorization", "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    // ------------------------------------------- per-risk records

    @Test
    void riskRunCreatesPerRiskItemsIncludingCritical() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/risk/run", "Payment Engine");
        assert run.get("findings").get("score").asInt() == 95;

        JsonNode page = getJson(token, "/api/v1/risk-items", "applicationName", "Payment Engine", "size", "100");
        JsonNode items = page.get("content");
        // One item per scored factor (6 factors for Payment Engine).
        assert items.size() == 6 : "expected 6 risk items, got " + items;
        boolean hasCritical = false;
        Set<String> riskIds = new HashSet<>();
        for (JsonNode item : items) {
            assert !item.get("riskId").asText().isBlank();
            assert !item.get("category").asText().isBlank();
            assert !item.get("description").asText().isBlank();
            assert !item.get("probability").asText().isBlank();
            assert !item.get("businessImpact").asText().isBlank();
            assert !item.get("evidence").asText().isBlank();
            assert !item.get("mitigation").asText().isBlank();
            assert !item.get("owner").asText().isBlank();
            assert item.get("status").asText().equals("OPEN");
            assert item.get("assessmentId").asLong() > 0;
            riskIds.add(item.get("riskId").asText());
            if (item.get("severity").asText().equals("CRITICAL")) {
                hasCritical = true;
            }
        }
        assert riskIds.contains("RSK-001");
        // Score 95 >= 85, so at least one item must be CRITICAL.
        assert hasCritical : "expected at least one CRITICAL risk item for score 95: " + items;

        // The aggregate endpoint is unchanged.
        JsonNode risks = getJson(token, "/api/v1/risks", "applicationName", "Payment Engine");
        assert risks.get("content").get(0).get("score").asInt() == 95;
        assert risks.get("content").get(0).get("level").asText().equals("HIGH");
    }

    // ------------------------------------------- readiness checklist

    @Test
    void readinessResponseCarriesThirteenItemChecklist() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        runAgent(token, "/api/v1/agents/readiness/run", "Savings Account");

        JsonNode page = getJson(token, "/api/v1/readiness", "applicationName", "Savings Account");
        JsonNode assessment = page.get("content").get(0);
        JsonNode checklist = assessment.get("checklist");
        assert checklist.size() == 13 : "expected 13 checklist items, got " + checklist;
        String[] expectedOrder = {"business requirements approval",
                "application analysis completion", "architecture approval",
                "data mapping approval", "migration validation", "code review",
                "unit testing", "integration testing", "regression testing",
                "security assessment", "regulatory review", "operational readiness",
                "open critical risks"};
        for (int i = 0; i < expectedOrder.length; i++) {
            assert checklist.get(i).get("item").asText().equals(expectedOrder[i])
                    : "checklist item " + i + " should be " + expectedOrder[i] + ": " + checklist;
            // With no agent runs yet, every item is PENDING with "no record yet".
            assert checklist.get(i).get("status").asText().equals("PENDING");
            assert checklist.get(i).get("detail").asText().equals("no record yet");
        }
        assert assessment.get("disclaimer").asText()
                .equals("A go-live recommendation is never production authorization.");
        assert assessment.get("goLiveRecommendation").asText()
                .equals("NO-GO — 13 of 13 readiness checks still pending");
        assert assessment.get("nextActions").size() == 13;
        assert assessment.get("openRisks").isEmpty();
        assert assessment.get("requiredApprovals").isEmpty();
    }

    @Test
    void checklistReflectsLiveStateAfterAgentRuns() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        runAgent(token, "/api/v1/agents/legacy-analysis/run", "Savings Account");
        runAgent(token, "/api/v1/agents/risk/run", "Savings Account");
        runAgent(token, "/api/v1/agents/testing/run", "Savings Account");
        runAgent(token, "/api/v1/agents/readiness/run", "Savings Account");

        JsonNode page = getJson(token, "/api/v1/readiness", "applicationName", "Savings Account");
        JsonNode checklist = page.get("content").get(0).get("checklist");
        assert checklist.size() == 13;
        // Application analysis completed (legacy-analysis run exists).
        assert checklist.get(1).get("status").asText().equals("COMPLETED");
        // Open HIGH risks exist for Savings Account, so the last item is PENDING, not FAILED.
        assert checklist.get(12).get("item").asText().equals("open critical risks");
        assert checklist.get(12).get("status").asText().equals("PENDING");
        assert !page.get("content").get(0).get("openRisks").isEmpty();
        // Testing items are PENDING (cases exist, none approved yet).
        assert checklist.get(6).get("status").asText().equals("PENDING");
        assert checklist.get(6).get("detail").asText().contains("of");
    }

    // ------------------------------------------- testing depth

    @Test
    void testingRunGeneratesAllTenOverdraftScenarios() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/testing/run", "Payment Engine");
        assert run.get("findings").get("testCaseCount").asInt() == 18;

        JsonNode page = getJson(token, "/api/v1/test-cases", "applicationName", "Payment Engine", "size", "100");
        JsonNode content = page.get("content");
        assert content.size() == 18;
        int overdraftCount = 0;
        Set<String> categories = new HashSet<>();
        for (JsonNode c : content) {
            if ("OVERDRAFT-001".equals(c.path("requirementRef").asText(null))) {
                overdraftCount++;
                categories.add(c.get("category").asText());
                assert !c.get("junitTemplate").asText().isBlank();
                assert c.get("junitTemplate").asText().contains("Generated template");
                assert !c.get("apiAutomationTemplate").asText().isBlank();
                assert c.get("apiAutomationTemplate").asText().contains("Generated template");
                assert !c.get("sqlValidationQuery").asText().isBlank();
                assert !c.get("coverageNote").asText().isBlank();
            }
        }
        assert overdraftCount == 10 : "expected 10 overdraft cases, got " + overdraftCount;
        // All nine test types appear across the overdraft suite.
        assert categories.size() == 9 : "expected 9 categories, got " + categories;
        assert categories.containsAll(Set.of("FUNCTIONAL", "NEGATIVE", "BOUNDARY",
                "INTEGRATION", "REGRESSION", "DATA_MIGRATION", "API", "PERFORMANCE", "SECURITY"));
    }

    // ------------------------------------------- recommendations depth

    @Test
    void internetBankingGetsReplaceWithBenefitsRisksDependencies() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult result = mockMvc.perform(post("/api/v1/agents/recommendations/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Internet Banking\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.strategy").value("REPLACE"))
                .andExpect(jsonPath("$.benefits").isNotEmpty())
                .andExpect(jsonPath("$.risks").isNotEmpty())
                .andExpect(jsonPath("$.dependencies").isNotEmpty())
                .andExpect(jsonPath("$.estimateDisclaimer")
                        .value("Rule-based estimate (heuristic model v1) — not a validated project commitment."))
                .andReturn();
        assert objectMapper.readTree(result.getResponse().getContentAsString())
                .get("rationale").asText().contains("no reusable code");
    }

    @Test
    void retireRuleFiresForNotStartedLowRiskWithNoReusableCode() {
        ApplicationSummary app = new ApplicationSummary(99L, "Retire Candidate", "Operations",
                "NOT_STARTED", "LOW", "REHOST");
        var recommendation = recommendationAgent.recommend(app);
        assert recommendation.getStrategy().equals("RETIRE")
                : "expected RETIRE, got " + recommendation.getStrategy();
        assert recommendation.getBenefitsJson() != null;
        assert recommendation.getRisksJson() != null;
        assert recommendation.getDependenciesJson() != null;
    }

    // ------------------------------------------- migration depth

    @Test
    void newMappingsAreAiSuggestedAndClarificationFlowWorks() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        long firstId = run.get("findings").get("mappingIds").get(0).asLong();
        long secondId = run.get("findings").get("mappingIds").get(1).asLong();
        long thirdId = run.get("findings").get("mappingIds").get(2).asLong();

        JsonNode page = getJson(token, "/api/v1/migration/mappings", "applicationName", "Savings Account", "size", "100");
        for (JsonNode m : page.get("content")) {
            assert m.get("status").asText().equals("AI_SUGGESTED");
            assert !m.get("sourceType").asText().isBlank();
            assert !m.get("targetType").asText().isBlank();
            assert !m.get("aiExplanation").asText().isBlank();
            assert m.get("validationStatus").asText().equals("UNVALIDATED");
        }

        // AI_SUGGESTED items are decidable: approve the first.
        mockMvc.perform(post("/api/v1/migration/mappings/" + firstId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Request clarification on the second: it leaves the pending queue.
        mockMvc.perform(post("/api/v1/migration/mappings/" + secondId + "/request-clarification")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"What is the source precision for ACCT_BAL?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_CLARIFICATION"));

        // A NEEDS_CLARIFICATION item cannot be decided.
        mockMvc.perform(post("/api/v1/migration/mappings/" + secondId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // The third (still AI_SUGGESTED) is in the pending queue.
        JsonNode queue = getJson(token, "/api/v1/approvals/pending");
        boolean found = false;
        for (JsonNode item : queue) {
            if (item.get("targetType").asText().equals("MIGRATION_MAPPING")
                    && item.get("targetId").asLong() == thirdId) {
                found = true;
            }
            if (item.get("targetType").asText().equals("MIGRATION_MAPPING")
                    && item.get("targetId").asLong() == secondId) {
                throw new AssertionError("NEEDS_CLARIFICATION item must not be in the queue");
            }
        }
        assert found : "expected AI_SUGGESTED mapping in the pending queue";
    }

    // ------------------------------------------- API modernization depth

    @Test
    void apiPlansCarryOpenApiSpecAndTemplates() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        runAgent(token, "/api/v1/agents/api-modernization/run", "Payment Engine");

        JsonNode page = getJson(token, "/api/v1/api-plans", "applicationName", "Payment Engine", "size", "100");
        assert page.get("content").size() == 3;
        for (JsonNode p : page.get("content")) {
            assert p.get("openApiSpec").asText().contains("openapi: 3.0.3");
            assert p.get("openApiSpec").asText().contains(p.get("restPath").asText());
            assert p.get("controllerTemplate").asText().contains("@RestController");
            assert p.get("controllerTemplate").asText().contains("Generated template");
            assert p.get("dtoTemplate").asText().contains("record");
            assert p.get("serviceInterfaceTemplate").asText().contains("interface");
            assert !p.get("backwardCompatNotes").asText().isBlank();
            assert !p.get("versioningNotes").asText().isBlank();
        }
    }

    // ------------------------------------------- domain depth

    @Test
    void kycWorkflowTransitionsAreValidated() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult created = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Kyc\",\"lastName\":\"Test\","
                                + "\"email\":\"kyc.test@example.com\",\"type\":\"INDIVIDUAL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kycStatus").value("NOT_STARTED"))
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asLong();

        // NOT_STARTED → VERIFIED is invalid (must go through IN_PROGRESS).
        mockMvc.perform(post("/api/v1/customers/" + id + "/kyc")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/customers/" + id + "/kyc")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kycStatus").value("IN_PROGRESS"));

        mockMvc.perform(post("/api/v1/customers/" + id + "/kyc")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kycStatus").value("VERIFIED"));

        // VERIFIED is terminal.
        mockMvc.perform(post("/api/v1/customers/" + id + "/kyc")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isBadRequest());

        // Unknown status is rejected.
        mockMvc.perform(post("/api/v1/customers/" + id + "/kyc")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void availableBalanceMovesWithBalanceAndTransactionsCarryDebitCredit() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult account = mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"type\":\"SAVINGS\",\"openingBalance\":1000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(1000))
                .andExpect(jsonPath("$.availableBalance").value(1000))
                .andReturn();
        long accountId = objectMapper.readTree(account.getResponse().getContentAsString())
                .get("id").asLong();

        mockMvc.perform(post("/api/v1/accounts/" + accountId + "/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEPOSIT\",\"amount\":100,"
                                + "\"description\":\"Test deposit\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creditAccountNumber").isNotEmpty())
                .andReturn();

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1100))
                .andExpect(jsonPath("$.availableBalance").value(1100));
    }

    @Test
    void loanEmiAndRepaymentFlow() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult loan = mockMvc.perform(post("/api/v1/loans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"type\":\"PERSONAL\",\"principalAmount\":12000,"
                                + "\"interestRateAnnualPct\":12,\"termMonths\":12}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emi").value(1066.19))
                .andExpect(jsonPath("$.repaymentStatus").value("CURRENT"))
                .andExpect(jsonPath("$.outstandingBalance").value(12000))
                .andReturn();
        long loanId = objectMapper.readTree(loan.getResponse().getContentAsString())
                .get("id").asLong();

        // Overpayment is rejected.
        mockMvc.perform(post("/api/v1/loans/" + loanId + "/repayments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":12001}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/loans/" + loanId + "/repayments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":2000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outstandingBalance").value(10000))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Paying the remainder closes the loan.
        mockMvc.perform(post("/api/v1/loans/" + loanId + "/repayments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outstandingBalance").value(0))
                .andExpect(jsonPath("$.status").value("PAID_OFF"))
                .andExpect(jsonPath("$.repaymentStatus").value("PAID_OFF"));

        // A paid-off loan takes no more repayments.
        mockMvc.perform(post("/api/v1/loans/" + loanId + "/repayments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void interestPostingAndReconciliation() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        // Seeded account 1: balance 18420.55; 3.25% for 30 days = 49.21.
        mockMvc.perform(post("/api/v1/accounts/1/interest")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"annualRatePct\":3.25,\"days\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(18469.76))
                .andExpect(jsonPath("$.availableBalance").value(18469.76));

        // A fresh account with a zero opening balance reconciles exactly.
        MvcResult account = mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"type\":\"SAVINGS\",\"openingBalance\":0}"))
                .andExpect(status().isCreated())
                .andReturn();
        long accountId = objectMapper.readTree(account.getResponse().getContentAsString())
                .get("id").asLong();
        String accountNumber = objectMapper.readTree(account.getResponse().getContentAsString())
                .get("accountNumber").asText();
        mockMvc.perform(post("/api/v1/accounts/" + accountId + "/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEPOSIT\",\"amount\":100}"))
                .andExpect(status().isCreated());

        JsonNode recon = getJson(token, "/api/v1/banking/reconciliation");
        assert recon.get("accountsChecked").asInt() == 11;
        assert recon.get("discrepancyCount").asInt() == 10
                : "expected the 10 seeded accounts to be discrepant: " + recon;
        for (JsonNode d : recon.get("discrepancies")) {
            assert !d.get("accountNumber").asText().equals(accountNumber)
                    : "fresh account must reconcile exactly";
        }
    }

    // ------------------------------------------- legacy analysis depth

    @Test
    void legacyAnalysisFindingsCarryGraphAndEvidence() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/legacy-analysis/run", "Payment Engine");
        JsonNode findings = run.get("findings");
        assert findings.get("dependencyGraph").get("nodes").size() >= 1;
        assert findings.get("dependencyGraph").get("edges").size() >= 1;
        assert !findings.get("evidence").isEmpty();
        JsonNode first = findings.get("evidence").get(0);
        assert !first.get("file").asText().isBlank();
        assert first.get("line").asInt() >= 1;
        assert !first.get("excerpt").asText().isBlank();
    }

    @Test
    void adHocAnalysisDetectsSecurityPatterns() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String code = "public class LoginService {\n"
                + "  private static final String PASSWORD = \"hunter2\";\n"
                + "  public String hash(String input) throws Exception {\n"
                + "    return MessageDigest.getInstance(\"MD5\").digest(input.getBytes()).toString();\n"
                + "  }\n"
                + "  public void find(String userId) {\n"
                + "    String sql = \"SELECT * FROM users WHERE id = \" + userId;\n"
                + "  }\n"
                + "}\n";
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "applicationName", "Payment Engine",
                "sourceCode", code,
                "fileName", "LoginService.java"));
        MvcResult result = mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode findings = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("findings");
        Set<String> patterns = new HashSet<>();
        findings.get("patterns").forEach(p -> patterns.add(p.asText()));
        assert patterns.contains("hardcoded-password") : "patterns: " + patterns;
        assert patterns.contains("weak-crypto") : "patterns: " + patterns;
        assert patterns.contains("sql-concatenation") : "patterns: " + patterns;
        boolean evidenceMentionsPassword = false;
        for (JsonNode e : findings.get("evidence")) {
            if (e.get("excerpt").asText().contains("PASSWORD")) {
                evidenceMentionsPassword = true;
                assert e.get("file").asText().equals("LoginService.java");
                assert e.get("line").asInt() == 2;
            }
        }
        assert evidenceMentionsPassword : "expected PASSWORD line in evidence: " + findings;
    }

    // ------------------------------------------- least privilege + audit

    @Test
    void forbiddenRolesGet403OnStateChangingEndpoints() throws Exception {
        String analystToken = loginAs("analyst@abcbank.demo");
        String qaToken = loginAs("qa@abcbank.demo");
        String developerToken = loginAs("developer@abcbank.demo");

        // Analyst may not post transactions or run agents.
        mockMvc.perform(post("/api/v1/accounts/1/transactions")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEPOSIT\",\"amount\":10}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/agents/risk/run")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Payment Engine\"}"))
                .andExpect(status().isForbidden());
        // QA may not open accounts.
        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + qaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"type\":\"SAVINGS\"}"))
                .andExpect(status().isForbidden());
        // Developer may open accounts (allowed role).
        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + developerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"type\":\"SAVINGS\"}"))
                .andExpect(status().isCreated());
        // Analyst may create customers (allowed role) — and reads stay open.
        mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Rbac\",\"lastName\":\"Check\","
                                + "\"email\":\"rbac.check@example.com\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk());
    }

    @Test
    void auditRecordsTransactionsCreatesAgentRunsAndDelegations() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        mockMvc.perform(post("/api/v1/accounts/1/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEPOSIT\",\"amount\":5,"
                                + "\"description\":\"Audit check\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Audit\",\"lastName\":\"Check\","
                                + "\"email\":\"audit.check@example.com\"}"))
                .andExpect(status().isCreated());
        runAgent(token, "/api/v1/agents/risk/run", "Payment Engine");
        MvcResult delegation = mockMvc.perform(post("/api/v1/approvals/delegations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"delegator\":\"admin@abcbank.demo\","
                                + "\"delegate\":\"architect@abcbank.demo\","
                                + "\"targetType\":\"RECOMMENDATION\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long delegationId = objectMapper.readTree(delegation.getResponse().getContentAsString())
                .get("id").asLong();
        mockMvc.perform(delete("/api/v1/approvals/delegations/" + delegationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        JsonNode audit = getJson(token, "/api/v1/audit?size=100");
        String body = audit.toString();
        assert body.contains("TRANSACTION_POST") : "expected TRANSACTION_POST in audit";
        assert body.contains("CUSTOMER_CREATE") : "expected CUSTOMER_CREATE in audit";
        assert body.contains("AGENT_RUN") : "expected AGENT_RUN in audit";
        assert body.contains("DELEGATION_CREATE") : "expected DELEGATION_CREATE in audit";
        assert body.contains("DELEGATION_DEACTIVATE") : "expected DELEGATION_DEACTIVATE in audit";
    }
}
