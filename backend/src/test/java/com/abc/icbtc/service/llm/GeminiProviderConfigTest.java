package com.abc.icbtc.service.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * provider selection in {@link LlmProviderConfig}. No test here
 * calls the real Google API and no real key appears in any test — the
 * "key" used below is a dummy string that only proves selection works.
 */
class GeminiProviderConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(LlmProviderConfig.class, MockLlmProvider.class,
                    GeminiLlmProvider.class)
            .withBean(ObjectMapper.class);

    @Test
    void geminiWithoutKeyFailsFast() {
        contextRunner.withPropertyValues("icbtc.llm.provider=gemini")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context).getFailure()
                            .hasMessageContaining("API key");
                });
    }

    @Test
    void geminiWithKeySelectsGeminiProvider() {
        contextRunner.withPropertyValues(
                        "icbtc.llm.provider=gemini",
                        "icbtc.llm.api-key=dummy-test-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // Three LlmProvider beans exist (mock, gemini, and the
                    // selected one); the config's bean is named "llmProvider".
                    LlmProvider selected = context.getBean("llmProvider", LlmProvider.class);
                    assertThat(selected).isInstanceOf(GeminiLlmProvider.class);
                    assertThat(selected.providerId()).isEqualTo("gemini");
                });
    }

    @Test
    void mockProviderIsSelectedByDefault() {
        contextRunner.withPropertyValues("icbtc.llm.provider=mock")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    LlmProvider selected = context.getBean("llmProvider", LlmProvider.class);
                    assertThat(selected).isInstanceOf(MockLlmProvider.class);
                    assertThat(selected.providerId()).isEqualTo("mock");
                });
    }

    @Test
    void unknownProviderFailsFast() {
        contextRunner.withPropertyValues("icbtc.llm.provider=bogus")
                .run(context -> assertThat(context).hasFailed());
    }
}
