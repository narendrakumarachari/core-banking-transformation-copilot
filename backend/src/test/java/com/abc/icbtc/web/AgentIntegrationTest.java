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
 * first AI agents (Legacy Code Analysis + Modernization
 * Recommendation) and the human approval workflow, end-to-end through the
 * HTTP API. Runs on the default (H2) profile with the seeded demo data.
 * Each test runs in a transaction that rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgentIntegrationTest {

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

    private long runRecommendation(String token, String applicationName) throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", applicationName));
        MvcResult result = mockMvc.perform(post("/api/v1/agents/recommendations/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }

    @Test
    void legacyAnalysisDetectsCobolAndSoapOnPaymentEngine() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Payment Engine"));
        mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agentType").value("legacy-code-analysis"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.targetName").value("Payment Engine"))
                .andExpect(jsonPath("$.findings.languages[0]").value("COBOL"))
                .andExpect(jsonPath("$.findings.patterns").isArray())
                .andExpect(jsonPath("$.findings.complexityScore").isNumber());
        MvcResult result = mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode findings = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("findings");
        var patterns = findings.get("patterns");
        boolean hasSoap = false;
        boolean hasBatch = false;
        for (JsonNode p : patterns) {
            if ("soap-endpoint".equals(p.asText())) {
                hasSoap = true;
            }
            if ("batch-job".equals(p.asText())) {
                hasBatch = true;
            }
        }
        assert hasSoap : "expected soap-endpoint pattern in " + patterns;
        assert hasBatch : "expected batch-job pattern in " + patterns;
        assert findings.get("complexityScore").asInt() >= 6
                : "expected complexity >= 6, got " + findings.get("complexityScore");
        assert !findings.get("businessRules").isEmpty() : "expected business rules to be quoted";
    }

    @Test
    void recommendationForPaymentEngineIsPendingWithRationale() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Payment Engine"));
        mockMvc.perform(post("/api/v1/agents/recommendations/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationName").value("Payment Engine"))
                .andExpect(jsonPath("$.strategy").value("RE_ARCHITECT"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rationale").isString())
                .andExpect(jsonPath("$.evidence.complexityScore").isNumber())
                .andExpect(jsonPath("$.confidence").isNumber());
    }

    @Test
    void approveFlowWritesAuditEventAndSecondApproveIsRejected() throws Exception {
        // Payment Engine is HIGH risk, so requires 2 distinct approvers.
        String token = loginAs("admin@abcbank.demo");
        String architectToken = loginAs("architect@abcbank.demo");
        long id = runRecommendation(token, "Payment Engine");

        // First approval: still PENDING, 1 of 2 approvals received.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.approvalsReceived").value(1))
                .andExpect(jsonPath("$.approvalsRequired").value(2));

        // Second approval: APPROVED, reviewed by the second approver.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + architectToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value("architect@abcbank.demo"))
                .andExpect(jsonPath("$.approvalsReceived").value(2));

        // A third decision is rejected with 400.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        MvcResult audit = mockMvc.perform(get("/api/v1/audit?size=20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String auditBody = audit.getResponse().getContentAsString();
        assert auditBody.contains("APPROVAL_APPROVED") : "expected APPROVAL_APPROVED in audit: " + auditBody;
    }

    @Test
    void rejectFlowRecordsReason() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        long id = runRecommendation(token, "Savings Account");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("reason", "Refactor is too risky before the batch migration"));
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reviewReason").value("Refactor is too risky before the batch migration"));
    }

    @Test
    void analystCannotApprove() throws Exception {
        String adminToken = loginAs("admin@abcbank.demo");
        long id = runRecommendation(adminToken, "Payment Engine");
        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());
        // Still pending afterwards.
        mockMvc.perform(get("/api/v1/recommendations/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void unauthenticatedRunIsUnauthorized() throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Payment Engine"));
        mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownApplicationIsNotFound() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Nonexistent System"));
        mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void analysisWithoutSamplesCompletesWithClearFinding() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Internet Banking"));
        MvcResult result = mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.findings.hasSamples").value(false))
                .andReturn();
        String response = result.getResponse().getContentAsString();
        assert response.contains("No code samples") : "expected no-samples note in " + response;
    }
}
