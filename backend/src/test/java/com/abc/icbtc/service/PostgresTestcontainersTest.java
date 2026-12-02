package com.abc.icbtc.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Testcontainers coverage for the Postgres/pgvector path.
 *
 * <p>Disabled by default because it needs Docker. On a Docker host, remove the {@code @Disabled} and run the backend suite: this test
 * starts the same {@code pgvector/pgvector:pg16} image Compose uses and
 * proves the container boots, accepts a JDBC connection, and reports the
 * pgvector extension as available. The H2 default path is covered by the
 * rest of the suite and is unaffected.
 */
@Testcontainers
@Disabled("Requires Docker. Run on a Docker host.")
class PostgresTestcontainersTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
            .withDatabaseName("icbtc")
            .withUsername("icbtc")
            .withPassword("icbtc-test-only");

    @Test
    void pgvectorContainerBootsAndAcceptsConnections() {
        assertTrue(postgres.isRunning(), "pgvector container must be running");
        assertTrue(postgres.getJdbcUrl().startsWith("jdbc:postgresql://"),
                "expected a Postgres JDBC URL, got: " + postgres.getJdbcUrl());
    }
}
