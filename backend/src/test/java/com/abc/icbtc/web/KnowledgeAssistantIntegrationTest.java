package com.abc.icbtc.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abc.icbtc.service.AuthService;
import com.abc.icbtc.web.dto.LoginRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Knowledge Assistant end-to-end through the HTTP API.
 * Runs on the default (H2) profile with the seeded demo documents.
 * Each test runs in a transaction that rolls back, so tests stay
 * independent of each other's ingests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class KnowledgeAssistantIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    private String adminToken() {
        return authService.login(new LoginRequest("admin@abcbank.demo", demoPassword)).token();
    }

    private String askJson(String question) {
        return "{\"question\":" + jsonString(question) + "}";
    }

    private String jsonString(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    @Test
    void askSavingsQuestionReturnsSavingsCitations() throws Exception {
        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(askJson("What is the interest rate on the ABC Bank savings account?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("mock"))
                .andExpect(jsonPath("$.model").value("icbtc-mock-llm-1"))
                .andExpect(jsonPath("$.disclaimer", containsString("Demo AI answer")))
                .andExpect(jsonPath("$.confidence", greaterThan(0.0)))
                .andExpect(jsonPath("$.citations", not(empty())))
                .andExpect(jsonPath("$.citations[0].documentTitle", containsString("Savings")))
                .andExpect(jsonPath("$.answer", containsString("Savings Account")));
    }

    @Test
    void askNonsenseQuestionReturnsNoCitations() throws Exception {
        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(askJson("zxqv blorp flibberty quantum toaster gibberish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.citations", empty()))
                .andExpect(jsonPath("$.confidence").value(0.0))
                .andExpect(jsonPath("$.answer", containsString("could not find")));
    }

    @Test
    void askWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(askJson("What is the savings account interest rate?")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void blankQuestionIsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listDocumentsShowsSixteenSeededDocuments() throws Exception {
        mockMvc.perform(get("/api/v1/knowledge/documents")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(16)))
                .andExpect(jsonPath("$.content[0].title").isNotEmpty());
    }

    @Test
    void ingestNewDocumentThenAskAboutIt() throws Exception {
        String token = adminToken();
        String newDoc = """
                {"title":"Widget Overdraft Facility Guide",
                 "source":"Internal product documentation / widget-overdraft-guide.md",
                 "content":"The Widget Overdraft Facility lets ABC Bank customers borrow up to 5,000 US dollars \
                 automatically when their current account balance falls below zero. The facility charges \
                 interest at 12.5 percent per year on the overdrawn amount, calculated daily. Customers can \
                 activate the Widget Overdraft Facility in online banking or at any branch, and the facility \
                 is reviewed every twelve months. If the overdraft is not repaid within 90 days, the account \
                 is referred to the collections team."}""";

        mockMvc.perform(post("/api/v1/knowledge/documents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newDoc))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Widget Overdraft Facility Guide"));

        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(askJson("How does the widget overdraft facility work?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.citations", not(empty())))
                .andExpect(jsonPath("$.citations[0].documentTitle",
                        containsString("Widget Overdraft")));
    }
}
