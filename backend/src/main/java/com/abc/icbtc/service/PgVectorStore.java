package com.abc.icbtc.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * The postgres-profile pgvector store.
 *
 * <p>Active ONLY when the {@code postgres} profile is on. On the H2 default
 * profile every method is a no-op (or returns an empty list) and the
 * {@link EntityManager} is never touched, so the default profile behaves
 * exactly as before this change.
 *
 * <p>Why native SQL instead of a JPA-mapped field: see the V15 migration
 * comment. In short, a {@code vector(384)} column cannot be mapped on the
 * entity without breaking H2 schema creation and Postgres schema
 * validation, so the column is owned by Flyway + this class.
 *
 * <p>Embeddings stored here are the deterministic hash embeddings from
 * {@link MockEmbeddingService} — NOT real model embeddings. That is
 * deliberate and documented: pgvector changes where similarity is computed,
 * not what is embedded. A real embedding model plugs in behind
 * {@link EmbeddingService} later; the values written here change, the
 * schema and queries do not.
 *
 * <p>Only active on the postgres profile. The SQL it builds is unit-tested
 * ({@link PgVectorQuery} / PgVectorQueryTest) and the profile gating is
 * unit-tested with mocks (RetrievalServiceTest).
 */
@Component
public class PgVectorStore {

    private static final Logger log = LoggerFactory.getLogger(PgVectorStore.class);

    private final Environment environment;

    @PersistenceContext
    private EntityManager entityManager;

    // @Autowired is required here: the class has
    // two constructors (this one + a package-private test-only one), so
    // without an explicit marker Spring falls back to looking for a no-arg
    // constructor and context startup fails with "No default constructor
    // found".
    @Autowired
    public PgVectorStore(Environment environment) {
        this.environment = environment;
    }

    /** Test-only constructor: lets tests supply a mock EntityManager. */
    PgVectorStore(Environment environment, EntityManager entityManager) {
        this.environment = environment;
        this.entityManager = entityManager;
        // Test constructor: assume the pgvector column exists.
        this.vectorColumnPresent = Boolean.TRUE;
    }

    /** True only when the postgres profile is active. */
    /** Cached: does knowledge_chunks.vector exist (pgvector installed when V15 ran)? */
    private volatile Boolean vectorColumnPresent;

    public boolean isEnabled() {
        if (environment == null || !environment.acceptsProfiles(Profiles.of("postgres"))) {
            return false;
        }
        if (vectorColumnPresent == null) {
            try {
                Number n = (Number) entityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_name = 'knowledge_chunks' AND column_name = 'vector'")
                        .getSingleResult();
                vectorColumnPresent = n.intValue() > 0;
                if (!vectorColumnPresent) {
                    log.warn("pgvector column not present (extension not installed); "
                            + "retrieval uses in-app cosine similarity on Postgres");
                }
            } catch (RuntimeException ex) {
                vectorColumnPresent = false;
            }
        }
        return vectorColumnPresent;
    }

    /**
     * Writes one chunk's vector into the pgvector column. No-op unless the
     * postgres profile is active. Called from
     * {@link KnowledgeDocumentService} right after a chunk is saved.
     */
    public void storeVector(long chunkId, float[] vector) {
        if (!isEnabled()) {
            return;
        }
        Query query = entityManager.createNativeQuery(PgVectorQuery.STORE_VECTOR_SQL);
        PgVectorQuery.storeParameters(chunkId, vector)
                .forEach(query::setParameter);
        int updated = query.executeUpdate();
        if (updated != 1) {
            log.warn("pgvector: storing vector for chunk {} updated {} rows (expected 1)",
                    chunkId, updated);
        }
    }

    /**
     * Returns the closest chunks by pgvector cosine distance, before Java
     * re-scoring. Empty list unless the postgres profile is active.
     * Row layout: chunk id, document id, document title, source, content,
     * cosine distance (0 = identical, 2 = opposite; 1 - distance is the
     * cosine similarity for normalised vectors).
     */
    @SuppressWarnings("unchecked")
    public List<PgVectorRow> search(float[] queryVector, RetrievalFilter filter, int limit) {
        if (!isEnabled()) {
            return List.of();
        }
        Query query = entityManager.createNativeQuery(PgVectorQuery.SEARCH_SQL);
        Map<String, Object> params = PgVectorQuery.searchParameters(queryVector, filter, limit);
        params.forEach(query::setParameter);
        List<Object[]> rows = query.getResultList();
        List<PgVectorRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new PgVectorRow(
                    ((Number) row[0]).longValue(),
                    ((Number) row[1]).longValue(),
                    (String) row[2],
                    (String) row[3],
                    (String) row[4],
                    ((Number) row[5]).doubleValue()));
        }
        return result;
    }

    /** One row of the pgvector similarity search, before Java re-scoring. */
    public record PgVectorRow(long chunkId, long documentId, String documentTitle,
                              String source, String content, double distance) {
    }
}
