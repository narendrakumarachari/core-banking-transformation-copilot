package com.abc.icbtc.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the pgvector native SQL used on the postgres profile.
 * Kept as pure static string construction so the query is unit-tested
 * directly (PgVectorQueryTest).
 *
 * <p>Similarity uses pgvector's {@code <=>} cosine-distance operator.
 * All embeddings stored here are L2-normalised (see
 * {@link MockEmbeddingService}), so cosine similarity is
 * {@code 1 - distance} and the operator's ordering matches cosine
 * similarity ordering. The query returns the closest candidates; the
 * caller re-scores them in Java with the standard blend
 * (0.7 cosine + 0.3 keyword overlap) and the MIN_SCORE threshold, exactly
 * as the H2 in-memory path does — pgvector only narrows the candidate set,
 * it never decides citability on its own.
 *
 * <p>Metadata filters are bound parameters, never string-interpolated
 * values. A null filter is passed as a null parameter and the
 * {@code (:param IS NULL OR...)} guard disables that predicate.
 */
public final class PgVectorQuery {

    /** Candidates fetched from pgvector before Java re-scoring. */
    public static final int CANDIDATE_LIMIT = 20;

    /** SQL for the similarity search. Positional layout of the SELECT list
     *  matches {@link PgVectorStore.PgVectorRow} (id, document_id, title,
     *  source, content, distance). */
    public static final String SEARCH_SQL = """
            SELECT kc.id, kc.document_id, kd.title, kd.source, kc.content,
                   (kc.vector <=> CAST(:queryVector AS vector)) AS distance
              FROM knowledge_chunks kc
              JOIN knowledge_documents kd ON kd.id = kc.document_id
             WHERE kc.vector IS NOT NULL
               AND (:documentId IS NULL OR kc.document_id = :documentId)
               AND (:source IS NULL OR kd.source = :source)
             ORDER BY kc.vector <=> CAST(:queryVector AS vector) ASC
             LIMIT :limit""";

    /** SQL that populates the vector column for one freshly ingested chunk. */
    public static final String STORE_VECTOR_SQL =
            "UPDATE knowledge_chunks SET vector = CAST(:vector AS vector) WHERE id = :chunkId";

    private PgVectorQuery() {
        // static helper only
    }

    /** Parameters for {@link #SEARCH_SQL}, in binding order. */
    public static Map<String, Object> searchParameters(float[] queryVector,
                                                        RetrievalFilter filter, int limit) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("queryVector", toVectorLiteral(queryVector));
        params.put("documentId", filter == null ? null : filter.documentId());
        params.put("source", filter == null ? null : filter.source());
        params.put("limit", limit);
        return params;
    }

    /** Parameters for {@link #STORE_VECTOR_SQL}. */
    public static Map<String, Object> storeParameters(long chunkId, float[] vector) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("vector", toVectorLiteral(vector));
        params.put("chunkId", chunkId);
        return params;
    }

    /**
     * Formats a vector as a pgvector text literal, e.g. {@code [0.1,0.0]}.
     * Values are rendered with {@link Float#toString(float)} — full
     * round-trip precision, no locale dependence, no scientific-notation
     * surprises beyond what Postgres accepts.
     */
    public static String toVectorLiteral(float[] vector) {
        if (vector == null) {
            throw new IllegalArgumentException("vector must not be null");
        }
        StringBuilder literal = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                literal.append(',');
            }
            literal.append(Float.toString(vector[i]));
        }
        return literal.append(']').toString();
    }
}
