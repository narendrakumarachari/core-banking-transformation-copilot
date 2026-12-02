package com.abc.icbtc.service;

import com.abc.icbtc.domain.Role;
import com.abc.icbtc.domain.User;
import com.abc.icbtc.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds the eight demo accounts on a fresh database — and only then. If any
 * users already exist, seeding is skipped entirely, so real accounts are
 * never overwritten.
 *
 * <p>Demo password: {@code ICBTC_DEMO_PASSWORD} env var, REQUIRED
 * The application fails fast at startup when it is unset — there
 * is no default demo password anywhere in the codebase.
 */
@Component
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoDataSeeder(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${icbtc.demo.password:}") String demoPassword) {
        if (demoPassword == null || demoPassword.isBlank()) {
            throw new IllegalStateException(
                    "ICBTC_DEMO_PASSWORD is not set. Set the ICBTC_DEMO_PASSWORD "
                    + "environment variable to the password for the seeded demo "
                    + "users. The application refuses to start without it — there "
                    + "is no default demo password.");
        }
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("Users already exist ({}), skipping demo data seeding", userRepository.count());
            return;
        }
        String hash = passwordEncoder.encode(demoPassword);
        create("admin@abcbank.demo", Role.ADMINISTRATOR, hash);
        create("analyst@abcbank.demo", Role.BUSINESS_ANALYST, hash);
        create("architect@abcbank.demo", Role.SOLUTION_ARCHITECT, hash);
        create("developer@abcbank.demo", Role.DEVELOPER, hash);
        create("data@abcbank.demo", Role.DATA_ENGINEER, hash);
        create("qa@abcbank.demo", Role.QA_ENGINEER, hash);
        create("pm@abcbank.demo", Role.PROJECT_MANAGER, hash);
        create("compliance@abcbank.demo", Role.COMPLIANCE_OFFICER, hash);
        log.info("Seeded 8 demo users");
    }

    private void create(String username, Role role, String passwordHash) {
        userRepository.save(new User(username, username, passwordHash, role));
    }
}
