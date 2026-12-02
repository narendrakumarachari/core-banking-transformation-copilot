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

/**
 * End-to-end slice: login, authorization rules and the dashboard endpoint,
 * against the real (H2) application context with the seeded demo users.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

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
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value(username))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token").asText();
    }

    @Test
    void loginSucceedsForAdmin() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        // Token is a JWT: three Base64URL segments.
        assert token.split("\\.").length == 3;
    }

    @Test
    void loginFailsWithWrongPassword() throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("username", "admin@abcbank.demo", "password", "wrong"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void loginFailsWithMissingFields() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    void dashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dashboardReturnsSummaryWithValidToken() throws Exception {
        String token = loginAs("analyst@abcbank.demo");
        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLegacyApplications").value(42))
                .andExpect(jsonPath("$.overallReadinessPct").value(41));
    }

    @Test
    void applicationsListRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/applications"))
                .andExpect(status().isUnauthorized());

        String token = loginAs("developer@abcbank.demo");
        mockMvc.perform(get("/api/v1/applications")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].name").value("Savings Account"));
    }

    @Test
    void auditIsForbiddenForAnalystButAllowedForAdmin() throws Exception {
        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(get("/api/v1/audit")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());

        String adminToken = loginAs("admin@abcbank.demo");
        mockMvc.perform(get("/api/v1/audit")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void unknownRouteReturnsNotFoundInsteadOfServerError() throws Exception {
        // an unmapped API path used to return 500.
        String token = loginAs("admin@abcbank.demo");
        mockMvc.perform(get("/api/v1/nonsense")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not found"));
    }
}
