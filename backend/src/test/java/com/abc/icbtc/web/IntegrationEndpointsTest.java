package com.abc.icbtc.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * GitHub and Jira integration endpoints with their
 * default mock clients. Every response must carry "source": "mock" and
 * the mock data must be deterministic.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IntegrationEndpointsTest {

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
    void mockGitHubReposReturnSourceMock() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult result = mockMvc.perform(get("/api/v1/integrations/github/repos")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assert body.get("source").asText().equals("mock") : body;
        assert body.get("repos").size() == 2 : body;
        assert body.get("repos").get(0).get("fullName").asText().equals("abc-bank/savings-account");
        assert body.get("repos").get(1).get("fullName").asText().equals("abc-bank/payment-engine");
        assert body.get("repos").get(0).get("mock").asBoolean();
    }

    @Test
    void mockGitHubContentsListSavingsAccountFiles() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult result = mockMvc.perform(
                        get("/api/v1/integrations/github/repos/abc-bank/savings-account/contents")
                                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assert body.get("source").asText().equals("mock");
        boolean hasSavingsCbl = false;
        for (JsonNode entry : body.get("contents")) {
            if (entry.get("name").asText().equals("SAVINGS.CBL")) {
                hasSavingsCbl = true;
            }
        }
        assert hasSavingsCbl : "SAVINGS.CBL missing from mock contents: " + body;
    }

    @Test
    void mockJiraIssuesReturnSourceMock() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult result = mockMvc.perform(get("/api/v1/integrations/jira/issues")
                        .param("project", "ABC")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assert body.get("source").asText().equals("mock") : body;
        assert body.get("project").asText().equals("ABC");
        assert body.get("issues").size() == 3 : body;
        assert body.get("issues").get(0).get("key").asText().equals("ABC-101");
        assert body.get("issues").get(0).get("mock").asBoolean();
    }

    @Test
    void mockJiraUnknownProjectReturnsEmpty() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult result = mockMvc.perform(get("/api/v1/integrations/jira/issues")
                        .param("project", "ZZZ")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assert body.get("source").asText().equals("mock");
        assert body.get("issues").isEmpty();
    }

    @Test
    void unauthenticatedIntegrationsReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/integrations/github/repos"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/integrations/jira/issues"))
                .andExpect(status().isUnauthorized());
    }
}
