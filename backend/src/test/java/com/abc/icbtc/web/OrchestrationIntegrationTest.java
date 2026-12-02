package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abc.icbtc.service.events.InMemoryEventPublisher;
import com.abc.icbtc.service.orchestration.DefaultOrchestrator;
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
 * the central orchestration layer and the mock
 * event publisher. End-to-end through the HTTP API on the default (H2)
 * profile with the seeded demo data. Each test runs in a transaction
 * that rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrchestrationIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InMemoryEventPublisher eventPublisher;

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

    private JsonNode orchestrate(String token, String request,
                                 String applicationName) throws Exception {
        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("request", request);
        if (applicationName != null) {
            payload.put("applicationName", applicationName);
        }
        MvcResult result = mockMvc.perform(post("/api/v1/orchestrate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private Set<String> agentTypes(JsonNode response) {
        Set<String> types = new HashSet<>();
        for (JsonNode agent : response.get("agentsInvoked")) {
            types.add(agent.get("agentType").asText());
        }
        return types;
    }

    private void assertAllCompleted(JsonNode response) {
        for (JsonNode agent : response.get("agentsInvoked")) {
            assert agent.get("status").asText().equals("COMPLETED")
                    : "agent " + agent.get("agentType").asText() + " not COMPLETED: " + agent;
        }
        assert response.get("errors").isEmpty() : "unexpected errors: " + response.get("errors");
    }

    @Test
    void classifyExplainAndModernise() {
        DefaultOrchestrator.Plan plan = DefaultOrchestrator.classify(
                "Explain the Savings Account application and recommend how to modernise it");
        assert plan.intent().equals("EXPLAIN_AND_MODERNISE") : plan.intent();
        assert plan.agentIds().contains("business-analysis");
        assert plan.agentIds().contains("legacy-code-analysis");
        assert plan.agentIds().contains("modernization-recommendation");
    }

    @Test
    void classifyRiskQuestion() {
        DefaultOrchestrator.Plan plan = DefaultOrchestrator.classify(
                "What are the compliance risks of the Payment Engine?");
        assert plan.intent().contains("RISK") : plan.intent();
        assert plan.agentIds().contains("risk-assessment");
        assert plan.agentIds().contains("knowledge-discovery");
    }

    @Test
    void classifyDataMigration() {
        DefaultOrchestrator.Plan plan = DefaultOrchestrator.classify(
                "Plan the data migration for the Savings Account schema");
        assert plan.agentIds().contains("data-migration") : plan.agentIds();
    }

    @Test
    void classifyReadinessAndTesting() {
        DefaultOrchestrator.Plan plan = DefaultOrchestrator.classify(
                "Is the Loan Management application ready for modernisation? "
                + "How should we test it?");
        assert plan.agentIds().contains("readiness") : plan.agentIds();
        assert plan.agentIds().contains("testing") : plan.agentIds();
    }

    @Test
    void explainAndModerniseInvokesFourAgentsLive() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode response = orchestrate(token,
                "Explain the Savings Account application and recommend how to modernise it",
                "Savings Account");
        assert response.get("intent").asText().equals("EXPLAIN_AND_MODERNISE");
        Set<String> types = agentTypes(response);
        assert types.contains("business-analysis") : types;
        assert types.contains("knowledge-discovery") : types;
        assert types.contains("legacy-code-analysis") : types;
        assert types.contains("modernization-recommendation") : types;
        assertAllCompleted(response);
        assert !response.get("combinedSummary").asText().isBlank();
        assert !response.get("traceId").asText().isBlank();
        assert response.get("requestedBy").asText().equals("admin@abcbank.demo");
        assert response.get("requestId").asLong() > 0;

        // The run is persisted and retrievable.
        long runId = response.get("requestId").asLong();
        MvcResult getResult = mockMvc.perform(get("/api/v1/orchestrate/runs/" + runId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode run = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assert run.get("intent").asText().equals("EXPLAIN_AND_MODERNISE");
        assert run.get("status").asText().equals("COMPLETED");
        assert run.get("traceId").asText().equals(response.get("traceId").asText());
    }

    @Test
    void questionOnlyUsesKnowledgeDiscovery() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode response = orchestrate(token,
                "What is the interest rate on a savings account?", null);
        assert response.get("intent").asText().contains("ASK") : response.get("intent");
        assert agentTypes(response).contains("knowledge-discovery");
        assertAllCompleted(response);
        assert response.get("combinedSummary").asText().contains("Savings Account")
                : response.get("combinedSummary");
    }

    @Test
    void riskRequestInvokesRiskAgent() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode response = orchestrate(token,
                "Assess the compliance risk of the Payment Engine", "Payment Engine");
        assert agentTypes(response).contains("risk-assessment") : agentTypes(response);
        assertAllCompleted(response);
    }

    @Test
    void runsListContainsNewRun() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode response = orchestrate(token, "Is the Savings Account ready?",
                "Savings Account");
        long runId = response.get("requestId").asLong();

        MvcResult result = mockMvc.perform(get("/api/v1/orchestrate/runs")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        boolean found = false;
        for (JsonNode entry : objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content")) {
            if (entry.get("id").asLong() == runId) {
                found = true;
            }
        }
        assert found : "orchestration run " + runId + " not in runs list";
    }

    @Test
    void unknownRunReturnsNotFound() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        mockMvc.perform(get("/api/v1/orchestrate/runs/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownApplicationRecordsFailureNotCrash() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode response = orchestrate(token,
                "Explain the No Such App application and recommend how to modernise it",
                "No Such App");
        // Every app-bound agent fails deterministically on the unknown
        // application; the errors are recorded, not a 500. Knowledge
        // Discovery needs no application, so it still completes and the
        // run is persisted as PARTIAL.
        assert !response.get("errors").isEmpty() : "expected recorded errors";
        assert agentTypes(response).contains("business-analysis");
        assert agentTypes(response).contains("knowledge-discovery");
        for (JsonNode agent : response.get("agentsInvoked")) {
            if (agent.get("agentType").asText().equals("knowledge-discovery")) {
                assert agent.get("status").asText().equals("COMPLETED") : agent;
            } else {
                assert agent.get("status").asText().equals("FAILED")
                        : "expected FAILED, got: " + agent;
            }
        }
        MvcResult getResult = mockMvc.perform(
                        get("/api/v1/orchestrate/runs/" + response.get("requestId").asLong())
                                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode run = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assert run.get("status").asText().equals("PARTIAL");
    }

    @Test
    void blankRequestReturnsBadRequest() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(java.util.Map.of("request", "   "));
        mockMvc.perform(post("/api/v1/orchestrate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedOrchestrateReturnsUnauthorized() throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("request", "Explain the Savings Account"));
        mockMvc.perform(post("/api/v1/orchestrate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mockPublisherRecordsAgentRunCompletedEvents() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        int before = eventPublisher.recentEvents().size();
        orchestrate(token, "What is the interest rate on a savings account?", null);
        var events = eventPublisher.recentEvents();
        assert events.size() > before : "no events published";
        boolean sawAgentRun = events.stream()
                .anyMatch(e -> e.eventType().equals("AGENT_RUN_COMPLETED"));
        boolean sawKnowledge = events.stream()
                .anyMatch(e -> e.eventType().equals("KNOWLEDGE_ASKED"));
        assert sawAgentRun : "no AGENT_RUN_COMPLETED event";
        assert sawKnowledge : "no KNOWLEDGE_ASKED event";
        assert events.stream().allMatch(e -> e.source().equals("mock"));
        assert eventPublisher.source().equals("mock");
    }
}
