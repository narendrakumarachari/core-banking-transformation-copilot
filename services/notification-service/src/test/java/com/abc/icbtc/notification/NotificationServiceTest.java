package com.abc.icbtc.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "icbtc.jwt.secret=" + NotificationServiceTest.SECRET,
        "spring.kafka.listener.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:notify-test;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class NotificationServiceTest {

    static final String SECRET = "c2VjcmV0LXNlY3JldC1zZWNyZXQtc2VjcmV0LXNlY3JldC0xMjM0NTY3ODkw";

    @Autowired
    private NotificationRouter router;

    @Autowired
    private MockMvc mockMvc;

    static String token(String user, String role) {
        return Jwts.builder().subject(user).claim("role", role).issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET))).compact();
    }

    @Test
    void copilotEventNotifiesRequesterAndApproverRolesOnceOnly() throws Exception {
        String payload = "{\"runId\":1,\"requirementAnalysisId\":7,\"title\":\"SMS on failure\","
                + "\"application\":\"Payment Engine\",\"requestedBy\":\"analyst@abcbank.demo\","
                + "\"pendingTests\":5,\"approvalsRequired\":2,\"traceId\":\"t1\"}";
        assertThat(router.handle("COPILOT_RUN_COMPLETED", payload)).hasSize(4);
        assertThat(router.handle("COPILOT_RUN_COMPLETED", payload)).isEmpty(); // idempotent
        assertThat(router.handle("KNOWLEDGE_ASKED", "{}")).isEmpty();

        // With producer event ids: a redelivery (same id) is skipped, but a new event with an
        // identical payload (e.g. re-profiling unchanged data) is still delivered.
        String dq = "{\"criticalIssues\":0,\"headline\":\"same\"}";
        assertThat(router.handle("DQ_PROFILE_COMPLETED", dq, "id-1")).isNotEmpty();
        assertThat(router.handle("DQ_PROFILE_COMPLETED", dq, "id-1")).isEmpty();
        assertThat(router.handle("DQ_PROFILE_COMPLETED", dq, "id-2")).isNotEmpty();

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + token("architect@abcbank.demo", "SOLUTION_ARCHITECT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value("Approval needed: SMS on failure"))
                .andExpect(jsonPath("$.unread").value(1));
        String analyst = token("analyst@abcbank.demo", "BUSINESS_ANALYST");
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + analyst))
                .andExpect(jsonPath("$.items[0].title").value("Copilot finished: SMS on failure"));
        mockMvc.perform(post("/api/v1/notifications/read-all").header("Authorization", "Bearer " + analyst))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + analyst))
                .andExpect(jsonPath("$.unread").value(0));
    }

    @Test
    void unbalancedReconciliationAlsoAlertsCompliance() throws Exception {
        assertThat(router.handle("RECONCILIATION_COMPLETED",
                "{\"balanced\":false,\"headline\":\"2 currencies differ\",\"runId\":\"r9\"}")).hasSize(3);
    }

    @Test
    void requestsWithoutAValidTokenAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/v1/notifications/admin/stats")
                        .header("Authorization", "Bearer " + token("qa@abcbank.demo", "QA_ENGINEER")))
                .andExpect(status().isForbidden());
    }
}
