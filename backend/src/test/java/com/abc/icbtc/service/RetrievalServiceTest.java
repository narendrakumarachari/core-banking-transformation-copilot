package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.domain.KnowledgeDocument;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.service.llm.RetrievedChunk;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Profile gating and metadata filtering in
 * {@link RetrievalService}, with the database mocked.
 */
class RetrievalServiceTest {

    private static final float[] QUESTION_VECTOR = vectorWith(0, 1.0f);
    private static final float[] CHUNK_VECTOR = vectorWith(0, 1.0f);

    @Test
    void h2FallbackUsesInMemoryScanAndNeverTouchesTheEntityManager() {
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = mock(EmbeddingService.class);
        PgVectorStore pgVector = disabledStore();
        KnowledgeChunk chunk = chunk(1L, doc(10L, "Savings Guide", "guide.pdf"),
                "The Savings Account pays 3.25 percent interest.");
        when(chunks.findAll()).thenReturn(List.of(chunk));
        when(embeddings.embed("savings interest")).thenReturn(QUESTION_VECTOR);
        when(embeddings.deserialize("[1.0]")).thenReturn(CHUNK_VECTOR);

        RetrievalService service = new RetrievalService(chunks, embeddings, pgVector);
        List<RetrievedChunk> result = service.retrieve("savings interest");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).documentTitle()).isEqualTo("Savings Guide");
        assertThat(result.get(0).score()).isGreaterThanOrEqualTo(RetrievalService.MIN_SCORE);
        verify(pgVector, never()).search(any(), any(), anyInt());
    }

    @Test
    void h2FallbackAppliesMetadataFiltersInMemory() {
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = mock(EmbeddingService.class);
        when(chunks.findAll()).thenReturn(List.of(
                chunk(1L, doc(10L, "Doc A", "a.pdf"), "savings interest rate"),
                chunk(2L, doc(20L, "Doc B", "b.pdf"), "savings interest rate")));
        when(embeddings.embed("savings")).thenReturn(QUESTION_VECTOR);
        when(embeddings.deserialize(any())).thenReturn(CHUNK_VECTOR);

        RetrievalService service = new RetrievalService(chunks, embeddings, disabledStore());
        List<RetrievedChunk> result =
                service.retrieve("savings", RetrievalFilter.byDocument(20L));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).documentId()).isEqualTo(20L);
    }

    @Test
    void h2FallbackAppliesSourceFilterInMemory() {
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = mock(EmbeddingService.class);
        when(chunks.findAll()).thenReturn(List.of(
                chunk(1L, doc(10L, "Doc A", "a.pdf"), "savings interest rate"),
                chunk(2L, doc(20L, "Doc B", "b.pdf"), "savings interest rate")));
        when(embeddings.embed("savings")).thenReturn(QUESTION_VECTOR);
        when(embeddings.deserialize(any())).thenReturn(CHUNK_VECTOR);

        RetrievalService service = new RetrievalService(chunks, embeddings, disabledStore());
        List<RetrievedChunk> result =
                service.retrieve("savings", RetrievalFilter.bySource("b.pdf"));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).source()).isEqualTo("b.pdf");
    }

    @Test
    void postgresPathUsesPgVectorSearchAndNeverCallsFindAll() {
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = mock(EmbeddingService.class);
        PgVectorStore pgVector = enabledStore(List.of(
                new PgVectorStore.PgVectorRow(5L, 10L, "Savings Guide", "guide.pdf",
                        "The Savings Account pays 3.25 percent interest.", 0.0)));
        when(embeddings.embed("savings interest")).thenReturn(QUESTION_VECTOR);

        RetrievalService service = new RetrievalService(chunks, embeddings, pgVector);
        List<RetrievedChunk> result =
                service.retrieve("savings interest", new RetrievalFilter(10L, "guide.pdf"));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).chunkId()).isEqualTo(5L);
        // Cosine distance 0 with a normalised vector means cosine 1.0, so the
        // blended score is 0.7 * 1.0 + 0.3 * overlap; overlap is 2/2 here.
        assertThat(result.get(0).score()).isEqualTo(1.0);
        verify(chunks, never()).findAll();
        verify(pgVector).search(QUESTION_VECTOR, new RetrievalFilter(10L, "guide.pdf"),
                PgVectorQuery.CANDIDATE_LIMIT);
    }

    @Test
    void postgresPathDropsCandidatesBelowMinScoreAndKeepsTopFour() {
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = mock(EmbeddingService.class);
        // Distance 1.0 => cosine 0.0; overlap 0 for unrelated text => score 0.
        PgVectorStore pgVector = enabledStore(List.of(
                new PgVectorStore.PgVectorRow(1L, 10L, "Unrelated", "u.pdf",
                        "completely different words here", 1.0)));
        when(embeddings.embed("savings interest")).thenReturn(QUESTION_VECTOR);

        RetrievalService service = new RetrievalService(chunks, embeddings, pgVector);
        assertThat(service.retrieve("savings interest")).isEmpty();
    }

    @Test
    void pgVectorStoreIsANoopWhenPostgresProfileIsOff() {
        Environment environment = mock(Environment.class);
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(false);
        EntityManager entityManager = mock(EntityManager.class);
        PgVectorStore store = new PgVectorStore(environment, entityManager);

        assertThat(store.isEnabled()).isFalse();
        assertThat(store.search(new float[]{1.0f}, RetrievalFilter.none(), 20)).isEmpty();
        store.storeVector(1L, new float[]{1.0f});
        verify(entityManager, never()).createNativeQuery(any(String.class));
    }

    @Test
    void pgVectorStoreRunsTheNativeSearchWhenPostgresProfileIsOn() {
        Environment environment = mock(Environment.class);
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(true);
        EntityManager entityManager = mock(EntityManager.class);
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(PgVectorQuery.SEARCH_SQL)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[]{3L, 10L, "Savings Guide", "guide.pdf", "savings content", 0.25}));
        PgVectorStore store = new PgVectorStore(environment, entityManager);

        List<PgVectorStore.PgVectorRow> rows =
                store.search(new float[]{1.0f, 0.0f}, RetrievalFilter.byDocument(10L), 20);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).distance()).isEqualTo(0.25);
        verify(query).setParameter("queryVector", "[1.0,0.0]");
        verify(query).setParameter("documentId", 10L);
        verify(query).setParameter("source", null);
    }

    private static PgVectorStore disabledStore() {
        PgVectorStore store = mock(PgVectorStore.class);
        when(store.isEnabled()).thenReturn(false);
        return store;
    }

    private static PgVectorStore enabledStore(List<PgVectorStore.PgVectorRow> rows) {
        PgVectorStore store = mock(PgVectorStore.class);
        when(store.isEnabled()).thenReturn(true);
        when(store.search(any(), any(), anyInt())).thenReturn(rows);
        return store;
    }

    private static KnowledgeDocument doc(Long id, String title, String source) {
        KnowledgeDocument document = new KnowledgeDocument(title, source, "content");
        setId(document, id);
        return document;
    }

    private static KnowledgeChunk chunk(Long id, KnowledgeDocument document, String content) {
        KnowledgeChunk chunk = new KnowledgeChunk(document, 0, content, "[1.0]");
        setId(chunk, id);
        return chunk;
    }

    private static void setId(Object entity, Long id) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static float[] vectorWith(int index, float value) {
        float[] vector = new float[EmbeddingService.DIMENSIONS];
        vector[index] = value;
        return vector;
    }
}
