package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * the dashboard endpoint serves live-computed KPIs and
 * they change as live state changes. Runs on the default (H2) profile
 * with the seeded demo data. Each test runs in a transaction that rolls
 * back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardIntegrationTest {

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

    @Test
    void summaryIsLiveAndMovesWhenAnAgentRuns() throws Exception {
        String token = loginAs("admin@abcbank.demo");

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationsAnalyzed").value(0))
                .andExpect(jsonPath("$.pendingApprovals").value(0))
                .andExpect(jsonPath("$.dataMigrationProgressPct").value(0))
                .andExpect(jsonPath("$.overallReadinessPct").value(41))
                .andExpect(jsonPath("$.sources.overallReadinessPct").value("synthetic"))
                .andExpect(jsonPath("$.sources.applicationsAnalyzed").value("live"))
                .andExpect(jsonPath("$.riskDistribution.low").value(2))
                .andExpect(jsonPath("$.riskDistribution.medium").value(3))
                .andExpect(jsonPath("$.riskDistribution.high").value(3))
                .andExpect(jsonPath("$.recentAiActivities").isEmpty());

        String runBody = objectMapper.writeValueAsString(
                java.util.Map.of("applicationName", "Payment Engine"));
        mockMvc.perform(post("/api/v1/agents/legacy-analysis/run")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationsAnalyzed").value(1))
                .andExpect(jsonPath("$.recentAiActivities[0]").value(
                        org.hamcrest.Matchers.containsString("Payment Engine")));
    }

    @Test
    void summaryRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary"))
                .andExpect(status().isUnauthorized());
    }
}
