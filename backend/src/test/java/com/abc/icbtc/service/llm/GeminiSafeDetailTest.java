package com.abc.icbtc.service.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Failure details written to the log never contain the API key. */
class GeminiSafeDetailTest {

    @Test
    void redactsKeysAndTruncates() {
        String fake = "AIza" + "x".repeat(35);
        String detail = GeminiLlmProvider.safeDetail(new RuntimeException(
                "429 RESOURCE_EXHAUSTED url=https://host/v1?key=" + fake + " Authorization: Bearer " + fake + " " + "y".repeat(300)));
        assertThat(detail).doesNotContain(fake).contains("429 RESOURCE_EXHAUSTED").contains("<redacted>");
        assertThat(detail.length()).isLessThanOrEqualTo(203);
    }
}
