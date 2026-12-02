package com.abc.icbtc.service;

/**
 * Optional metadata filters for knowledge retrieval.
 * Both fields are optional: a null field means "do not filter on this".
 * Applied in the pgvector native query on the postgres profile and in the
 * in-memory scan on the H2 default profile, so filtering behaves the same
 * on both profiles.
 */
public record RetrievalFilter(Long documentId, String source) {

    public static RetrievalFilter none() {
        return new RetrievalFilter(null, null);
    }

    public static RetrievalFilter byDocument(Long documentId) {
        return new RetrievalFilter(documentId, null);
    }

    public static RetrievalFilter bySource(String source) {
        return new RetrievalFilter(null, source);
    }
}
