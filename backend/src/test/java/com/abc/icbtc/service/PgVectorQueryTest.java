package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The pgvector native SQL. The query text is pinned here: the cosine-distance operator, the vector cast, the metadata
 * filters and the candidate limit.
 */
class PgVectorQueryTest {

    @Test
    void searchSqlUsesCosineDistanceOperatorAndVectorCast() {
        assertThat(PgVectorQuery.SEARCH_SQL).contains("kc.vector <=> CAST(:queryVector AS vector)");
        assertThat(PgVectorQuery.SEARCH_SQL).contains("ORDER BY kc.vector <=> CAST(:queryVector AS vector)");
    }

    @Test
    void searchSqlSkipsRowsWithoutAVectorAndAppliesMetadataFilters() {
        assertThat(PgVectorQuery.SEARCH_SQL).contains("kc.vector IS NOT NULL");
        assertThat(PgVectorQuery.SEARCH_SQL)
                .contains("(:documentId IS NULL OR kc.document_id = :documentId)");
        assertThat(PgVectorQuery.SEARCH_SQL)
                .contains("(:source IS NULL OR kd.source = :source)");
        assertThat(PgVectorQuery.SEARCH_SQL).contains("LIMIT :limit");
    }

    @Test
    void searchParametersBindFiltersAndLimit() {
        var params = PgVectorQuery.searchParameters(
                new float[]{0.5f, 0.0f, -1.0f}, new RetrievalFilter(42L, "handbook.pdf"), 20);
        assertThat(params.get("queryVector")).isEqualTo("[0.5,0.0,-1.0]");
        assertThat(params.get("documentId")).isEqualTo(42L);
        assertThat(params.get("source")).isEqualTo("handbook.pdf");
        assertThat(params.get("limit")).isEqualTo(20);
    }

    @Test
    void searchParametersWithNoFilterBindNullsSoPredicatesAreDisabled() {
        var params = PgVectorQuery.searchParameters(new float[]{1.0f}, RetrievalFilter.none(), 20);
        assertThat(params.get("documentId")).isNull();
        assertThat(params.get("source")).isNull();
    }

    @Test
    void storeSqlUpdatesTheVectorColumnForOneChunk() {
        assertThat(PgVectorQuery.STORE_VECTOR_SQL)
                .isEqualTo("UPDATE knowledge_chunks SET vector = CAST(:vector AS vector) WHERE id = :chunkId");
        var params = PgVectorQuery.storeParameters(7L, new float[]{0.25f, 0.75f});
        assertThat(params.get("vector")).isEqualTo("[0.25,0.75]");
        assertThat(params.get("chunkId")).isEqualTo(7L);
    }

    @Test
    void vectorLiteralFormatsWithBracketsAndCommas() {
        assertThat(PgVectorQuery.toVectorLiteral(new float[0])).isEqualTo("[]");
        assertThat(PgVectorQuery.toVectorLiteral(new float[]{1.0f, 0.0f})).isEqualTo("[1.0,0.0]");
    }
}
