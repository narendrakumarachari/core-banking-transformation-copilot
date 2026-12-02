package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * the remaining five specialised AI agents (Data Migration, API
 * Modernization, Testing, Risk Assessment, Readiness) and their approval
 * workflows, end-to-end through the HTTP API. Runs on the default (H2)
 * profile with the seeded demo data. Each test runs in a transaction that
 * rolls back.
 *
 * <p>Note: role-denied status codes are also verified live with curl after
 * the build (MockMvc does not perform the error dispatch that the live
 * server does — a 403 under MockMvc was once a 401 live).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SpecialistAgentsIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    @Test
    void dataMigrationRunCreatesMappingsIncludingCustAcct() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        assert run.get("status").asText().equals("COMPLETED");
        assert run.get("findings").get("mappingCount").asInt() >= 3;

        MvcResult result = mockMvc.perform(get("/api/v1/migration/mappings")
                        .param("applicationName", "Savings Account")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content");
        assert content.size() == 6;
        JsonNode custAcct = null;
        for (JsonNode m : content) {
            if (m.get("sourceField").asText().equals("CUST_ACCT")) {
                custAcct = m;
            }
        }
        assert custAcct != null;
        assert custAcct.get("targetField").asText().equals("accountNumber");
        assert custAcct.get("targetEntity").asText().equals("Account");
        // new mappings start AI_SUGGESTED, not PENDING.
        assert custAcct.get("status").asText().equals("AI_SUGGESTED");
        assert custAcct.get("sourceType").asText().equals("CHAR(20)");
        assert custAcct.get("targetType").asText().equals("VARCHAR(20)");
        assert custAcct.get("validationStatus").asText().equals("UNVALIDATED");
        assert !custAcct.get("aiExplanation").asText().isBlank();
    }

    @Test
    void mappingApproveFlow() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        long mappingId = run.get("findings").get("mappingIds").get(0).asLong();

        // Analyst approve is forbidden (403).
        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(post("/api/v1/migration/mappings/" + mappingId + "/approve")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());

        // Admin approve succeeds and records the reviewer.
        mockMvc.perform(post("/api/v1/migration/mappings/" + mappingId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value("admin@abcbank.demo"));

        // A second decision is rejected with 400.
        mockMvc.perform(post("/api/v1/migration/mappings/" + mappingId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // The analyst's 403 changed nothing: the mapping is APPROVED by the admin.
        mockMvc.perform(get("/api/v1/migration/mappings/" + mappingId)
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void apiModernizationRunCreatesPlansIncludingPostTransactions() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/api-modernization/run", "Payment Engine");
        assert run.get("findings").get("planCount").asInt() >= 2;

        MvcResult result = mockMvc.perform(get("/api/v1/api-plans")
                        .param("applicationName", "Payment Engine")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content");
        assert content.size() == 3;
        boolean hasPostTransactions = false;
        for (JsonNode p : content) {
            if (p.get("httpMethod").asText().equals("POST")
                    && p.get("restPath").asText().equals("/api/v1/accounts/{id}/transactions")) {
                hasPostTransactions = true;
            }
        }
        assert hasPostTransactions;
    }

    @Test
    void apiPlanApproveFlow() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/api-modernization/run", "Payment Engine");
        long planId = run.get("findings").get("planIds").get(0).asLong();

        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(post("/api/v1/api-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/api-plans/" + planId + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"endpoint design needs review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reviewReason").value("endpoint design needs review"));

        mockMvc.perform(post("/api/v1/api-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testingRunCreatesCasesIncludingBoundaryOverdraft() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/testing/run", "Payment Engine");
        assert run.get("findings").get("testCaseCount").asInt() >= 4;

        MvcResult result = mockMvc.perform(get("/api/v1/test-cases")
                        .param("applicationName", "Payment Engine")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content");
        boolean hasOverdraftCase = false;
        int securityCount = 0;
        for (JsonNode c : content) {
            if (c.get("category").asText().equals("BOUNDARY")
                    && c.get("name").asText()
                            .equals("Overdraft withdrawal is rejected and the balance is unchanged")) {
                hasOverdraftCase = true;
            }
            if (c.get("category").asText().equals("SECURITY")) {
                securityCount++;
            }
        }
        assert hasOverdraftCase;
        // the overdraft suite adds one more SECURITY case
        // (invalid account returns 404), so the suite now has 3.
        assert securityCount == 3;
    }

    @Test
    void testCaseApproveFlow() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/testing/run", "Payment Engine");
        long caseId = run.get("findings").get("testCaseIds").get(0).asLong();

        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(post("/api/v1/test-cases/" + caseId + "/approve")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());

        // Payment Engine is HIGH risk: 2 distinct approvers are required.
        mockMvc.perform(post("/api/v1/test-cases/" + caseId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.approvalsReceived").value(1))
                .andExpect(jsonPath("$.approvalsRequired").value(2));

        String architectToken = loginAs("architect@abcbank.demo");
        mockMvc.perform(post("/api/v1/test-cases/" + caseId + "/approve")
                        .header("Authorization", "Bearer " + architectToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/test-cases/" + caseId + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"too late\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void riskRunOnPaymentEngineIsHigh() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/risk/run", "Payment Engine");
        assert run.get("status").asText().equals("COMPLETED");
        assert run.get("findings").get("score").asInt() >= 70;
        assert run.get("findings").get("level").asText().equals("HIGH");

        mockMvc.perform(get("/api/v1/risks")
                        .param("applicationName", "Payment Engine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].score").value(95))
                .andExpect(jsonPath("$.content[0].level").value("HIGH"))
                .andExpect(jsonPath("$.content[0].factors.length()").value(6));
    }

    @Test
    void readinessRunOnAllAssessesEightApplications() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(java.util.Map.of());
        MvcResult result = mockMvc.perform(post("/api/v1/agents/readiness/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode run = objectMapper.readTree(result.getResponse().getContentAsString());
        assert run.get("findings").get("assessmentCount").asInt() == 8;

        mockMvc.perform(get("/api/v1/readiness")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(8))
                .andExpect(jsonPath("$.page.totalElements").value(8));
    }

    @Test
    void readinessRunForOneApplication() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/readiness/run", "Savings Account");
        assert run.get("findings").get("assessmentCount").asInt() == 1;
        assert run.get("findings").get("assessments").get(0).get("applicationName").asText()
                .equals("Savings Account");
        assert run.get("findings").get("assessments").get(0).get("score").asInt() >= 0;
    }

    @Test
    void agentRunsListIncludesSpecialistAgents() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        runAgent(token, "/api/v1/agents/risk/run", "Payment Engine");

        MvcResult result = mockMvc.perform(get("/api/v1/agents/runs")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content");
        int migrationRuns = 0;
        int riskRuns = 0;
        for (JsonNode r : content) {
            if (r.get("agentType").asText().equals("data-migration")) {
                migrationRuns++;
            }
            if (r.get("agentType").asText().equals("risk-assessment")) {
                riskRuns++;
            }
        }
        assert migrationRuns == 1;
        assert riskRuns == 1;
    }

    @Test
    void unauthenticatedRunIs401() throws Exception {
        mockMvc.perform(post("/api/v1/agents/data-migration/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"Savings Account\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownApplicationIs404() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        mockMvc.perform(post("/api/v1/agents/risk/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationName\":\"No Such App\"}"))
                .andExpect(status().isNotFound());
    }
}
