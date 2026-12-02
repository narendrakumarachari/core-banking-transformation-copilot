package com.abc.icbtc.service.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.abc.icbtc.service.llm.RetrievedChunk;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for PII redaction, grounding (A7) and requirement rules (B). */
class AiSafetyUnitTest {

    @Test
    void piiIsRedactedBeforeLeavingThePlatform() {
        PiiRedactor.Result r = PiiRedactor.redactWithCounts("Email ada@example.com, card 4111 1111 1111 1111, "
                + "SSN 123-45-6789, phone (555) 010-2000, account ACC-12345, IBAN GB82 WEST 1234 5698 7654 32. "
                + "Rate is 3.25 percent from 2026-01-01.");
        assertThat(r.text()).doesNotContain("ada@example.com").doesNotContain("4111").doesNotContain("123-45-6789")
                .doesNotContain("ACC-12345").doesNotContain("WEST").contains("3.25 percent").contains("2026-01-01");
        assertThat(r.counts()).containsKeys("EMAIL", "CARD", "SSN", "ACCOUNT", "IBAN");
    }

    @Test
    void nonLuhnDigitRunsAreNotTreatedAsCards() {
        assertThat(PiiRedactor.redact("Order 1234 5678 9012 3456 ships")).contains("1234 5678");
    }

    @Test
    void groundingFlagsUnsupportedSentencesAndKeepsUsedCitationsOnly() {
        List<RetrievedChunk> chunks = List.of(
                new RetrievedChunk(1L, 1L, "Savings Guide", "s", "x", 0.9,
                        "Every savings account earns interest at a variable annual rate of 3.25 percent."),
                new RetrievedChunk(2L, 2L, "Batch Schedule", "b", "y", 0.4,
                        "The nightly batch runs between 22:00 and 04:00."));
        GroundingChecker.Report ok = GroundingChecker.check(
                "Savings accounts earn interest at a variable annual rate of 3.25 percent [Savings Guide].", chunks);
        assertThat(ok.faithfulness()).isEqualTo(1.0);
        assertThat(ok.usedChunkIds()).containsExactly(1L);

        GroundingChecker.Report bad = GroundingChecker.check(
                "Savings accounts earn interest at 7.5 percent and customers receive a free toaster gift.", chunks);
        assertThat(bad.grounded()).isFalse();
        assertThat(bad.faithfulness()).isLessThan(1.0);
    }

    @Test
    void requirementRulesFindGapsAndContradictions() {
        String text = "The overdraft fee must be charged daily. The overdraft fee must not be charged daily. "
                + "The rate is 5% and the rate is 7%.";
        assertThat(RequirementAnalysisService.ruleContradictions(text)).hasSizeGreaterThanOrEqualTo(2);
        List<RequirementAnalysisService.AffectedEntity> entities = RequirementAnalysisService.ruleEntities(text);
        assertThat(RequirementAnalysisService.ruleGaps(text, entities))
                .anyMatch(g -> g.contains("acceptance criteria"))
                .anyMatch(g -> g.contains("notification"));
    }

    @Test
    void fencedLlmJsonIsUnwrapped() {
        assertThat(AiReasoner.stripFences("```json\n{\"a\": 1}\n```")).isEqualTo("{\"a\": 1}");
        assertThat(AiReasoner.stripFences("Here you go: {\"a\": 1} thanks")).isEqualTo("{\"a\": 1}");
    }
}
