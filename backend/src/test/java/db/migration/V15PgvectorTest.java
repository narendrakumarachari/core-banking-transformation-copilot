package db.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;

/**
 * V15 is a Java migration so the pgvector DDL only runs on
 * Postgres. On H2 (default/test profile) it is a no-op — proven here with
 * mocks — and Flyway still discovers it as a pending migration.
 */
class V15PgvectorTest {

    @Test
    void migrateIsANoopOnH2() throws Exception {
        org.flywaydb.core.api.migration.Context context = contextFor("H2");
        Connection connection = context.getConnection();

        new V15__pgvector().migrate(context);

        verify(connection, never()).createStatement();
    }

    @Test
    void migrateRunsPgVectorDdlOnPostgres() throws Exception {
        org.flywaydb.core.api.migration.Context context = contextFor("PostgreSQL");
        Statement statement = mock(Statement.class);
        java.sql.ResultSet available = mock(java.sql.ResultSet.class);
        when(available.next()).thenReturn(true);
        when(statement.executeQuery(org.mockito.ArgumentMatchers.anyString())).thenReturn(available);
        when(context.getConnection().createStatement()).thenReturn(statement);

        new V15__pgvector().migrate(context);

        verify(statement).execute("CREATE EXTENSION IF NOT EXISTS vector");
        verify(statement).execute("ALTER TABLE knowledge_chunks "
                + "ADD COLUMN IF NOT EXISTS vector vector(384)");
        verify(statement).execute("CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_vector "
                + "ON knowledge_chunks USING hnsw (vector vector_cosine_ops)");
    }

    @Test
    void flywayDiscoversV15AsAPendingJavaMigration() {
        Flyway flyway = Flyway.configure()
                .dataSource("jdbc:h2:mem:v15discovery;DB_CLOSE_DELAY=-1", "sa", "")
                .locations("classpath:db/migration")
                .load();
        MigrationInfo[] pending = flyway.info().pending();

        assertThat(pending).anySatisfy(info -> {
            assertThat(info.getVersion().getVersion()).isEqualTo("15");
            // Flyway 11 reports Java-based migrations as type JDBC.
            assertThat(info.getType().name()).isEqualTo("JDBC");
        });
    }

    private static org.flywaydb.core.api.migration.Context contextFor(String productName)
            throws Exception {
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        when(metaData.getDatabaseProductName()).thenReturn(productName);
        Connection connection = mock(Connection.class);
        when(connection.getMetaData()).thenReturn(metaData);
        org.flywaydb.core.api.migration.Context context =
                mock(org.flywaydb.core.api.migration.Context.class);
        when(context.getConnection()).thenReturn(connection);
        return context;
    }
}
