package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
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
 * approval workflow hardening — multi-approver policy,
 * delegation, escalation, the unified pending queue and decision history.
 * Runs on the default (H2) profile with the seeded demo data. Each test
 * runs in a transaction that rolls back.
 *
 * <p>Note: role-denied status codes are also verified live with curl after
 * the build (MockMvc does not perform the error dispatch that the live
 * server does — a 403 under MockMvc was once a 401 live).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApprovalWorkflowIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @PersistenceContext
    private EntityManager entityManager;

    private String loginAs(String username) throws Exception {
        String body = objectMapper.writeValueAsString(
                Map.of("username", username, "password", demoPassword));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    private long runRecommendation(String token, String applicationName) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("applicationName", applicationName));
        MvcResult result = mockMvc.perform(post("/api/v1/agents/recommendations/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode runAgent(String token, String path, String applicationName) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("applicationName", applicationName));
        MvcResult result = mockMvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void highRiskRecommendationNeedsTwoDistinctApprovers() throws Exception {
        String adminToken = loginAs("admin@abcbank.demo");
        String architectToken = loginAs("architect@abcbank.demo");
        long id = runRecommendation(adminToken, "Payment Engine");

        // First approval: still PENDING, 1 of 2.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.approvalsReceived").value(1))
                .andExpect(jsonPath("$.approvalsRequired").value(2));

        // Same user approving again is rejected with 400.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Second distinct approver: APPROVED.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + architectToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvalsReceived").value(2))
                .andExpect(jsonPath("$.reviewedBy").value("architect@abcbank.demo"));

        // Decision history records both approvals in order.
        MvcResult history = mockMvc.perform(
                        get("/api/v1/approvals/RECOMMENDATION/" + id + "/decisions")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode decisions = objectMapper.readTree(history.getResponse().getContentAsString());
        assert decisions.size() == 2 : "expected 2 decisions, got " + decisions;
        assert decisions.get(0).get("decidedBy").asText().equals("admin@abcbank.demo");
        assert decisions.get(1).get("decidedBy").asText().equals("architect@abcbank.demo");
        assert decisions.get(1).get("decision").asText().equals("APPROVED");
    }

    @Test
    void lowRiskMappingNeedsOneApprover() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/data-migration/run", "ATM Switch");
        long mappingId = run.get("findings").get("mappingIds").get(0).asLong();

        mockMvc.perform(post("/api/v1/migration/mappings/" + mappingId + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvalsReceived").value(1))
                .andExpect(jsonPath("$.approvalsRequired").value(1));
    }

    @Test
    void rejectionOnHighRiskItemRejectsImmediately() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        long id = runRecommendation(token, "Payment Engine");

        mockMvc.perform(post("/api/v1/recommendations/" + id + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Strategy is wrong for this quarter\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.approvalsReceived").value(0))
                .andExpect(jsonPath("$.approvalsRequired").value(2));

        // No further decision is possible after a rejection.
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delegationLetsDelegateApproveOnBehalfOfDelegator() throws Exception {
        String adminToken = loginAs("admin@abcbank.demo");
        String pmToken = loginAs("pm@abcbank.demo");

        // Only an admin may create a delegation.
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("delegator", "architect@abcbank.demo");
        body.put("delegate", "pm@abcbank.demo");
        body.put("targetType", null);
        body.put("expiresAt", Instant.now().plus(Duration.ofDays(30)).toString());
        mockMvc.perform(post("/api/v1/approvals/delegations")
                        .header("Authorization", "Bearer " + pmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post("/api/v1/approvals/delegations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.delegator").value("architect@abcbank.demo"))
                .andExpect(jsonPath("$.delegate").value("pm@abcbank.demo"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long delegationId = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asLong();

        // The delegate approves: recorded as the delegate's own decision,
        // with the delegation noted.
        long id = runRecommendation(adminToken, "Payment Engine");
        mockMvc.perform(post("/api/v1/recommendations/" + id + "/approve")
                        .header("Authorization", "Bearer " + pmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.approvalsReceived").value(1));

        MvcResult history = mockMvc.perform(
                        get("/api/v1/approvals/RECOMMENDATION/" + id + "/decisions")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode decisions = objectMapper.readTree(history.getResponse().getContentAsString());
        assert decisions.size() == 1 : "expected 1 decision, got " + decisions;
        assert decisions.get(0).get("decidedBy").asText().equals("pm@abcbank.demo");
        assert decisions.get(0).get("reason").asText()
                .contains("[on behalf of architect@abcbank.demo]")
                : "expected delegation note in " + decisions.get(0);

        // Deactivating the delegation removes it from the admin's list view.
        mockMvc.perform(delete("/api/v1/approvals/delegations/" + delegationId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void expiredDelegationCannotBeCreated() throws Exception {
        String adminToken = loginAs("admin@abcbank.demo");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("delegator", "architect@abcbank.demo");
        body.put("delegate", "pm@abcbank.demo");
        body.put("targetType", null);
        body.put("expiresAt", Instant.now().minus(Duration.ofDays(1)).toString());
        mockMvc.perform(post("/api/v1/approvals/delegations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void oldPendingItemAppearsAsEscalated() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        long mappingId = run.get("findings").get("mappingIds").get(0).asLong();

        // Backdate the item 8 days (threshold is 7) with a native update:
        // createdAt is not updatable through JPA.
        entityManager.createNativeQuery("UPDATE migration_mappings SET created_at = ? WHERE id = ?")
                .setParameter(1, Timestamp.from(Instant.now().minus(Duration.ofDays(8))))
                .setParameter(2, mappingId)
                .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        MvcResult result = mockMvc.perform(get("/api/v1/approvals/escalated")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode escalated = objectMapper.readTree(result.getResponse().getContentAsString());
        boolean found = false;
        for (JsonNode item : escalated) {
            if ("MIGRATION_MAPPING".equals(item.get("targetType").asText())
                    && item.get("targetId").asLong() == mappingId) {
                found = true;
                assert item.get("escalated").asBoolean();
                assert item.get("ageDays").asLong() >= 8
                        : "expected ageDays >= 8, got " + item.get("ageDays");
            }
        }
        assert found : "expected the backdated mapping in the escalated list: " + escalated;
    }

    @Test
    void pendingQueueListsAllFourTypes() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        runRecommendation(token, "Savings Account");
        runAgent(token, "/api/v1/agents/data-migration/run", "Savings Account");
        runAgent(token, "/api/v1/agents/api-modernization/run", "Payment Engine");
        runAgent(token, "/api/v1/agents/testing/run", "Payment Engine");

        MvcResult result = mockMvc.perform(get("/api/v1/approvals/pending")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queue = objectMapper.readTree(result.getResponse().getContentAsString());
        assert !queue.isEmpty() : "expected a non-empty pending queue";
        boolean hasRecommendation = false;
        boolean hasMapping = false;
        boolean hasPlan = false;
        boolean hasTestCase = false;
        for (JsonNode item : queue) {
            assert item.get("status").asText().equals("PENDING");
            assert item.get("approvalsRequired").asInt() >= 1;
            switch (item.get("targetType").asText()) {
                case "RECOMMENDATION" -> hasRecommendation = true;
                case "MIGRATION_MAPPING" -> hasMapping = true;
                case "API_PLAN" -> hasPlan = true;
                case "TEST_CASE" -> hasTestCase = true;
                default -> throw new AssertionError("unknown type " + item.get("targetType"));
            }
        }
        assert hasRecommendation && hasMapping && hasPlan && hasTestCase
                : "expected all four types in the queue: " + queue;
    }

    @Test
    void unknownTargetTypeDecisionsIsBadRequest() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        mockMvc.perform(get("/api/v1/approvals/BOGUS/1/decisions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
