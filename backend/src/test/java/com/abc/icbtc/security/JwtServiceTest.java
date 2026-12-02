package com.abc.icbtc.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

class JwtServiceTest {

    private JwtService jwtService;
    private UserDetails userDetails;

    @BeforeEach
    void setUp() {
        // Test-only secret, generated fresh per run: no secret literal in
        // source. The old DEV-ONLY fallback is gone.
        jwtService = new JwtService(randomTestSecret(), 3_600_000);
        jwtService.init();
        userDetails = User.withUsername("admin@abcbank.demo")
                .password("ignored")
                .authorities("ROLE_ADMINISTRATOR")
                .build();
    }

    @Test
    void generateAndValidateToken() {
        String token = jwtService.generateToken(userDetails, "ADMINISTRATOR");

        assertThat(token).isNotBlank();
        assertThat(jwtService.extractUsername(token)).isEqualTo("admin@abcbank.demo");
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMINISTRATOR");
        assertThat(jwtService.isValid(token, userDetails)).isTrue();
    }

    @Test
    void tokenForDifferentUserIsInvalid() {
        String token = jwtService.generateToken(userDetails, "ADMINISTRATOR");
        UserDetails other = User.withUsername("analyst@abcbank.demo")
                .password("ignored")
                .authorities("ROLE_BUSINESS_ANALYST")
                .build();

        assertThat(jwtService.isValid(token, other)).isFalse();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken(userDetails, "ADMINISTRATOR");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.extractUsername(tampered))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void expirationIsConfigured() {
        assertThat(jwtService.getExpirationMs()).isEqualTo(3_600_000);
    }

    @Test
    void missingSecretFailsFastAtStartup() {
        JwtService unconfigured = new JwtService("", 3_600_000);

        assertThatThrownBy(unconfigured::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ICBTC_JWT_SECRET is not set");
    }

    @Test
    void blankSecretFailsFastAtStartup() {
        JwtService unconfigured = new JwtService("   ", 3_600_000);

        assertThatThrownBy(unconfigured::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ICBTC_JWT_SECRET is not set");
    }

    @Test
    void invalidSecretFailsFastAtStartup() {
        JwtService misconfigured = new JwtService("not-base64!!!", 3_600_000);

        assertThatThrownBy(misconfigured::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ICBTC_JWT_SECRET");
    }

    /** A fresh 256-bit test secret, Base64-encoded. Never a literal. */
    private static String randomTestSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
