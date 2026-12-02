package db.migration;

import java.sql.Connection;
import java.sql.Statement;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * ICBTC Flyway migration V15 — pgvector column for real RAG.
 *
 * <p>Why a Java migration instead of the usual {@code V15__pgvector.sql}:
 * pgvector DDL ({@code CREATE EXTENSION vector}, the {@code vector(384)}
 * column type) is not valid SQL on H2, and Flyway runs every migration
 * against H2 in the test context — the test classpath's
 * {@code application.properties} shadows the main one, so the main
 * {@code spring.flyway.enabled=false} never applies there (this is also
 * why the V1–V12 migrations are written in H2-compatible SQL, and why
 * V13's Postgres-only {@code UPDATE... FROM} currently fails the suite).
 * A {@code.sql} V15 would therefore break the H2 default profile, which
 * the design explicitly forbids. This Java migration makes the
 * DDL conditional on the actual database product instead: on Postgres it
 * creates the extension, the column and the HNSW index; on H2 (default and
 * test profiles) it is a no-op that is still recorded as applied, so the
 * H2 schema — created from the JPA entities — is completely unaffected.
 *
 * <p>The {@code vector} column stores the same 384-dimensional
 * deterministic hash embedding that {@code embedding_json} already holds
 * (see {@code EmbeddingService} / {@code MockEmbeddingService}). The hash
 * embedding STAYS the local embedding until a real embedding model/key is
 * supplied — pgvector changes WHERE similarity is computed (in Postgres,
 * via the {@code <=>} cosine-distance operator) not WHAT is embedded. A
 * real embedding model would only change the values written here, never
 * this schema.
 *
 * <p>Deliberate design decision: the column is NOT mapped as a JPA field
 * on {@code KnowledgeChunk}. A {@code vector(384)} columnDefinition would
 * break the H2 default profile (H2 has no vector type, so
 * ddl-auto=create-drop would fail) and would fail Hibernate's
 * ddl-auto=validate on Postgres (a String field expects varchar, not
 * vector). The column is therefore owned by Flyway + native SQL only
 * ({@code PgVectorStore}): populated on ingest and read by the native
 * similarity query. {@code embedding_json} remains the JPA-visible copy
 * used by the H2 in-memory path.
 *
 * <p>Rows ingested before this migration have a NULL vector and are
 * skipped by the similarity query ({@code vector IS NOT NULL});
 * re-ingesting a document populates them, because the deterministic
 * embedding is recomputed from the chunk text. A SQL-only backfill is
 * impossible — the hash embedding cannot be computed in SQL.
 *
 * <p>Requires the pgvector extension, which the Compose stack provides
 * (image pgvector/pgvector:pg16). A plain-Postgres host without the
 * extension will fail this migration at CREATE EXTENSION.
 *
 * <p>Runs on PostgreSQL only.
 */
public class V15__pgvector extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String product = connection.getMetaData().getDatabaseProductName();
        if (product == null || !product.toLowerCase().contains("postgres")) {
            // H2 (default/test profile): pgvector does not exist here and
            // the H2 retrieval path uses embedding_json instead. Record the
            // migration as applied without touching the schema.
            return;
        }
        try (Statement statement = connection.createStatement()) {
            // Skip cleanly when the pgvector extension is not installed on this server
            // (e.g. a stock Windows PostgreSQL install): retrieval then scores in the app.
            try (java.sql.ResultSet rs = statement.executeQuery(
                    "SELECT 1 FROM pg_available_extensions WHERE name = 'vector'")) {
                if (!rs.next()) {
                    org.slf4j.LoggerFactory.getLogger(V15__pgvector.class).warn(
                            "pgvector extension is not available on this PostgreSQL server; "
                            + "skipping the vector column (in-app similarity is used instead)");
                    return;
                }
            }
            statement.execute("CREATE EXTENSION IF NOT EXISTS vector");
            statement.execute("ALTER TABLE knowledge_chunks "
                    + "ADD COLUMN IF NOT EXISTS vector vector(384)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_vector "
                    + "ON knowledge_chunks USING hnsw (vector vector_cosine_ops)");
        }
    }
}
