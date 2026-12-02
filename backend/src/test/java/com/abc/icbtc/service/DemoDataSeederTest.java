package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * the demo password is required — the seeder fails fast
 * at startup when ICBTC_DEMO_PASSWORD is unset, instead of falling back
 * to a default password.
 */
class DemoDataSeederTest {

    @Test
    void missingDemoPasswordFailsFastAtStartup() {
        assertThatThrownBy(() -> new DemoDataSeeder(null, null, ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ICBTC_DEMO_PASSWORD is not set");
    }

    @Test
    void blankDemoPasswordFailsFastAtStartup() {
        assertThatThrownBy(() -> new DemoDataSeeder(null, null, "   "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ICBTC_DEMO_PASSWORD is not set");
    }
}
