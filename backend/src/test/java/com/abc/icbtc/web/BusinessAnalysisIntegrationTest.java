package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * the Business Analysis Agent — the ninth agent of the nine-agent architecture. End-to-end through the HTTP API. Runs on the
 * default (H2) profile with the seeded demo data and knowledge documents.
 * Each test runs in a transaction that rolls back.
 *
 * <p>Note: role-denied status codes are also verified live with curl after
 * the build (MockMvc does not perform the error dispatch that the live
 * server does — a 403 under MockMvc was once a 401 live).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BusinessAnalysisIntegrationTest {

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

    private JsonNode runAnalysis(String token, String applicationName, String topic)
            throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", applicationName, "topic", topic));
        MvcResult result = mockMvc.perform(post("/api/v1/agents/business-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getAnalysis(String token, long analysisId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/business-analyses/" + analysisId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void interestRunQuotesSavingsRateAndCitesRealDocuments() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAnalysis(token, "Savings Account", "interest");
        assert run.get("status").asText().equals("COMPLETED");
        assert run.get("findings").get("covered").asBoolean();
        assert run.get("findings").get("confidence").asDouble() > 0.0;
        assert run.get("findings").get("ruleCount").asInt() >= 1;
        long analysisId = run.get("findings").get("analysisId").asLong();

        JsonNode analysis = getAnalysis(token, analysisId);
        assert analysis.get("applicationName").asText().equals("Savings Account");
        assert analysis.get("topic").asText().equals("interest");

        // The 3.25% savings rate must be quoted verbatim from the document.
        boolean quotesRate = false;
        boolean citesSavingsGuide = false;
        Set<Long> citedDocumentIds = new HashSet<>();
        for (String field : new String[]{"businessRules", "workflowSteps", "lifecycleStates"}) {
            for (JsonNode item : analysis.get(field)) {
                assert item.get("label").asText().equals("DOCUMENTED");
                assert item.get("chunkId").asLong() > 0;
                assert item.get("documentId").asLong() > 0;
                citedDocumentIds.add(item.get("documentId").asLong());
                if (item.get("text").asText().contains("3.25")) {
                    quotesRate = true;
                }
                if (item.get("documentTitle").asText().contains("Savings Account")) {
                    citesSavingsGuide = true;
                }
            }
        }
        assert quotesRate : "no extracted statement quotes the 3.25% rate";
        assert citesSavingsGuide : "no statement cites the Savings Account guide";

        // Every cited document id must exist in the knowledge store —
        // citations are never fabricated.
        MvcResult docsResult = mockMvc.perform(get("/api/v1/knowledge/documents")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        Set<Long> knownDocumentIds = new HashSet<>();
        for (JsonNode doc : objectMapper.readTree(docsResult.getResponse().getContentAsString())
                .get("content")) {
            knownDocumentIds.add(doc.get("id").asLong());
        }
        assert knownDocumentIds.containsAll(citedDocumentIds)
                : "cited document ids " + citedDocumentIds + " not in " + knownDocumentIds;
    }

    @Test
    void uncoveredTopicReturnsHonestEmptyResult() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAnalysis(token, "Savings Account", "quantum flux capacitor calibration");
        assert run.get("status").asText().equals("COMPLETED");
        assert !run.get("findings").get("covered").asBoolean();
        assert run.get("findings").get("confidence").asDouble() == 0.0;
        long analysisId = run.get("findings").get("analysisId").asLong();

        JsonNode analysis = getAnalysis(token, analysisId);
        assert analysis.get("businessRules").isEmpty();
        assert analysis.get("workflowSteps").isEmpty();
        assert analysis.get("lifecycleStates").isEmpty();
        assert !analysis.get("gaps").isEmpty();
        for (JsonNode gap : analysis.get("gaps")) {
            assert gap.get("label").asText().equals("ASSUMED");
        }
        assert analysis.get("summary").asText().contains("No documented workflow found");
    }

    @Test
    void loanOriginationRunFindsStagesAndRules() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAnalysis(token, "Loan Management", "loan origination");
        assert run.get("status").asText().equals("COMPLETED");
        assert run.get("findings").get("covered").asBoolean();
        assert run.get("findings").get("stepCount").asInt() >= 1;
        assert run.get("findings").get("ruleCount").asInt() >= 1;
        long analysisId = run.get("findings").get("analysisId").asLong();

        JsonNode analysis = getAnalysis(token, analysisId);
        boolean mentionsStages = false;
        boolean quotesThreshold = false;
        for (JsonNode step : analysis.get("workflowSteps")) {
            if (step.get("text").asText().contains("five stages")) {
                mentionsStages = true;
            }
        }
        for (JsonNode rule : analysis.get("businessRules")) {
            if (rule.get("text").asText().contains("45 percent")
                    || rule.get("text").asText().contains("100,000")) {
                quotesThreshold = true;
            }
        }
        assert mentionsStages : "no step mentions the five origination stages";
        assert quotesThreshold : "no rule quotes a loan threshold (45 percent / 100,000)";
    }

    @Test
    void runAppearsInAgentRunHistory() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        JsonNode run = runAnalysis(token, "Savings Account", "interest");
        long runId = run.get("id").asLong();

        MvcResult result = mockMvc.perform(get("/api/v1/agents/runs")
                        .param("size", "100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        boolean found = false;
        for (JsonNode entry : objectMapper.readTree(result.getResponse().getContentAsString())
                .get("content")) {
            if (entry.get("id").asLong() == runId
                    && entry.get("agentType").asText().equals("business-analysis")) {
                found = true;
            }
        }
        assert found : "business-analysis run " + runId + " not in agent run history";
    }

    @Test
    void unknownApplicationReturnsNotFound() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "No Such App", "topic", "interest"));
        mockMvc.perform(post("/api/v1/agents/business-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingTopicReturnsBadRequest() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Savings Account"));
        mockMvc.perform(post("/api/v1/agents/business-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        String blankBody = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Savings Account", "topic", "   "));
        mockMvc.perform(post("/api/v1/agents/business-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blankBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedRunReturnsUnauthorized() throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Savings Account", "topic", "interest"));
        mockMvc.perform(post("/api/v1/agents/business-analysis/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }
}
