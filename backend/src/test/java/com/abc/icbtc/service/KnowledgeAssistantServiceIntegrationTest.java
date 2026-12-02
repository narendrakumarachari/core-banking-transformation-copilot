package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.abc.icbtc.web.dto.AskResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

/**
 * end-to-end ask flow at the service layer against
 * the real H2 database and the real RetrievalService — retrieve → generate
 * (mock provider) → cite → persist the AskRecord.
 *
 * <p>Service-layer rather than MockMvc on purpose: the HTTP ask tests in
 * {@code KnowledgeAssistantIntegrationTest} currently cannot run because a
 * sibling workstream's SecurityConfig contains an illegal path pattern
 * (a double-star segment in the middle of an agents run pattern), which
 * throws PatternParseException in the security filter before any POST
 * reaches a controller. That is  file to fix; this test proves
 * retrieval/assistant path itself works on the H2 default
 * profile.
 */
@SpringBootTest
@TestPropertySource(properties = {
        // Valid 256-bit Base64 secret for this test context only
        // requires ICBTC_JWT_SECRET; the shared test properties value
        // is too short). Not a production secret.
        "icbtc.jwt.secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh4="
})
class KnowledgeAssistantServiceIntegrationTest {

    @Autowired
    private KnowledgeAssistantService assistant;

    @Test
    void askSavingsQuestionReturnsCitationsFromTheMockProvider() {
        authenticateAsAdmin();
        AskResponse response = assistant.ask("What is the Savings Account interest rate?");

        assertThat(response.provider()).isEqualTo("mock");
        assertThat(response.model()).isEqualTo("icbtc-mock-llm-1");
        assertThat(response.answer()).contains("3.25");
        assertThat(response.citations()).isNotEmpty();
        assertThat(response.citations().get(0).documentTitle()).isNotBlank();
        assertThat(response.confidence()).isGreaterThan(0.0);
        assertThat(response.askId()).isNotNull();
        assertThat(response.disclaimer()).contains("Demo AI answer");
    }

    @Test
    void askNonsenseQuestionReturnsNoCitationsAndZeroConfidence() {
        authenticateAsAdmin();
        // Same gibberish question as KnowledgeAssistantIntegrationTest: tokens
        // with no overlap against any seeded document.
        AskResponse response = assistant.ask("zxqv blorp flibberty quantum toaster gibberish");

        assertThat(response.citations()).isEmpty();
        assertThat(response.confidence()).isEqualTo(0.0);
        assertThat(response.answer()).contains("could not find any relevant information");
        assertThat(response.askId()).isNotNull();
    }

    private static void authenticateAsAdmin() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@abcbank.demo", null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
    }
}
