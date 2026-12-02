package com.abc.icbtc.dq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "icbtc.jwt.secret=" + DataQualityServiceTest.SECRET,
        "icbtc.dq.customers=1000", "icbtc.dq.accounts=1600",
        "spring.datasource.url=jdbc:h2:mem:dq-test;DB_CLOSE_DELAY=-1",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration"})
@AutoConfigureMockMvc
class DataQualityServiceTest {

    static final String SECRET = "c2VjcmV0LXNlY3JldC1zZWNyZXQtc2VjcmV0LXNlY3JldC0xMjM0NTY3ODkw";

    @Autowired
    private DataQualityService service;

    @Autowired
    private MockMvc mockMvc;

    static String token(String role) {
        return Jwts.builder().subject(role.toLowerCase() + "@abcbank.demo").claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET))).compact();
    }

    @Test
    @SuppressWarnings("unchecked")
    void profilingFindsEveryPlantedDefectType() {
        Map<String, Object> p = service.profile(false);
        List<DataQualityService.Issue> issues = (List<DataQualityService.Issue>) p.get("issues");
        assertThat(issues).hasSize(10).allMatch(i -> i.count() > 0, "every planted defect type is found");
        assertThat((long) p.get("criticalIssues")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void dryRunReconcilesCountsAndControlTotalsWithQuarantineExplainingDifferences() {
        Map<String, Object> r = service.dryRun();
        assertThat(r.get("countsBalance")).isEqualTo(true);
        assertThat(r.get("sumsBalance")).isEqualTo(true);
        assertThat((long) r.get("quarantinedCount")).isPositive();
        assertThat(((Number) r.get("sourceCount")).longValue())
                .isEqualTo((long) r.get("migratedCount") + (long) r.get("quarantinedCount"));
    }

    @Test
    void dualRunExposesTheLegacyTruncationDefect() {
        Map<String, Object> r = service.dualRun(31);
        assertThat((int) r.get("mismatchedAccounts")).isPositive();
        assertThat(r.get("balanced")).isEqualTo(false);
        assertThat(((java.math.BigDecimal) r.get("totalDifference")).signum()).isPositive();
    }

    @Test
    void runningMigrationsIsRestrictedButReadingIsOpenToSignedInUsers() throws Exception {
        mockMvc.perform(get("/api/v1/data-quality/summary").header("Authorization", "Bearer " + token("QA_ENGINEER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.headline").exists());
        mockMvc.perform(post("/api/v1/data-quality/dry-run").header("Authorization", "Bearer " + token("QA_ENGINEER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/data-quality/dry-run").header("Authorization",
                "Bearer " + token("DATA_ENGINEER"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/data-quality/lineage")).andExpect(status().is4xxClientError());
    }
}
