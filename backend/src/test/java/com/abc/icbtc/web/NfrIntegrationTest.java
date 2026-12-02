package com.abc.icbtc.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abc.icbtc.service.KnowledgeDocumentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * non-functional behaviour end to end — the async
 * knowledge reindex runs on the background executor and completes, the
 * admin reindex endpoint accepts (202) for ADMINISTRATOR and refuses
 * (403) for other roles, and the cached system-info endpoint answers
 * identically on repeat calls.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NfrIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private KnowledgeDocumentService documentService;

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
    void reindexAsyncCompletesOnTheBackgroundExecutor() throws Exception {
        CompletableFuture<Integer> future = documentService.reindexAsync();
        int reindexed = future.get(30, TimeUnit.SECONDS);
        assertTrue(reindexed > 0, "seeded knowledge documents must yield chunks");
    }

    @Test
    void adminReindexEndpointAcceptsForAdminAndRefusesForAnalyst() throws Exception {
        String adminToken = loginAs("admin@abcbank.demo");
        mockMvc.perform(post("/api/v1/admin/knowledge/reindex")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("STARTED"));

        String analystToken = loginAs("analyst@abcbank.demo");
        mockMvc.perform(post("/api/v1/admin/knowledge/reindex")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void systemInfoIsStableAcrossRepeatCalls() throws Exception {
        String token = loginAs("admin@abcbank.demo");
        MvcResult first = mockMvc.perform(get("/api/v1/system/info")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult second = mockMvc.perform(get("/api/v1/system/info")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(first.getResponse().getContentAsString(),
                second.getResponse().getContentAsString());
    }
}
