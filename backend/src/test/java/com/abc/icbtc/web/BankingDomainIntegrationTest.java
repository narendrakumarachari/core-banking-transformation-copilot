package com.abc.icbtc.web;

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
 * core banking domain end-to-end through the HTTP API.
 * Runs on the default (H2) profile with the seeded demo data.
 * Each test runs in a transaction that rolls back, so tests stay
 * independent of each other's creates.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BankingDomainIntegrationTest {

    @Value("${icbtc.demo.password}")
    private String demoPassword;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    private String adminToken() {
        return authService.login(new LoginRequest("admin@abcbank.demo", demoPassword)).token();
    }

    @Test
    void bankingSummaryReflectsSeededData() throws Exception {
        mockMvc.perform(get("/api/v1/banking/summary")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(6))
                .andExpect(jsonPath("$.totalAccounts").value(10))
                .andExpect(jsonPath("$.totalLoans").value(3))
                .andExpect(jsonPath("$.totalTransactions").value(20));
    }

    @Test
    void customersListAndDetail() throws Exception {
        String token = adminToken();
        mockMvc.perform(get("/api/v1/customers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].customerNumber").value("CUST-1001"))
                .andExpect(jsonPath("$.content[0].fullName").value("Priya Sharma"));
        mockMvc.perform(get("/api/v1/customers/1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("priya.sharma@example.com"));
    }

    @Test
    void createCustomerThenAccountThenTransactions() throws Exception {
        String token = adminToken();

        String customerJson = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Test","lastName":"User",
                                 "email":"test.user@example.com","type":"INDIVIDUAL"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerNumber").exists())
                .andReturn().getResponse().getContentAsString();
        long customerId = Long.parseLong(customerJson.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));

        String accountJson = mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":%d,"type":"SAVINGS","openingBalance":1000.00}""".formatted(customerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(1000.00))
                .andReturn().getResponse().getContentAsString();
        long accountId = Long.parseLong(accountJson.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));

        mockMvc.perform(post("/api/v1/accounts/" + accountId + "/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"DEPOSIT","amount":250.00,"description":"Test deposit"}"""))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1250.00));

        // Withdrawal beyond the balance is rejected, balance unchanged.
        mockMvc.perform(post("/api/v1/accounts/" + accountId + "/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"WITHDRAWAL","amount":99999.00,"description":"Too much"}"""))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1250.00));
    }

    @Test
    void duplicateCustomerEmailIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Priya","lastName":"Clone",
                                 "email":"priya.sharma@example.com"}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bankingEndpointsRequireAuth() throws Exception {
        mockMvc.perform(get("/api/v1/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/banking/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void loansListShowsSeededLoans() throws Exception {
        mockMvc.perform(get("/api/v1/loans")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].loanNumber").value("LOAN-1001"))
                .andExpect(jsonPath("$.content[0].outstandingBalance").value(342180.50));
    }
}
