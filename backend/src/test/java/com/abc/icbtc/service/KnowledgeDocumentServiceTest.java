package com.abc.icbtc.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.domain.KnowledgeDocument;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.repository.KnowledgeDocumentRepository;
import com.abc.icbtc.web.dto.CreateKnowledgeDocumentRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * chunk ingestion mirrors the embedding into the pgvector
 * column when the postgres profile is active, and does nothing extra on
 * the H2 default profile.
 */
class KnowledgeDocumentServiceTest {

    // ingestion requires a privileged role, so these unit
    // tests run as an administrator; the security context is cleared after
    // each test.
    @BeforeEach
    void setAdminAuthentication() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("test-admin", null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ingestPopulatesPgVectorColumnWhenEnabled() {
        KnowledgeDocumentRepository documents = mock(KnowledgeDocumentRepository.class);
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = new MockEmbeddingService(new ObjectMapper());
        PgVectorStore pgVector = mock(PgVectorStore.class);
        KnowledgeDocument savedDoc =
                new KnowledgeDocument("Guide", "guide.pdf", "The Savings Account pays 3.25 percent.");
        when(documents.save(any())).thenReturn(savedDoc);
        KnowledgeChunk savedChunk = mock(KnowledgeChunk.class);
        when(savedChunk.getId()).thenReturn(99L);
        when(chunks.save(any())).thenReturn(savedChunk);

        KnowledgeDocumentService service =
                new KnowledgeDocumentService(documents, chunks, embeddings, pgVector);
        service.ingest(new CreateKnowledgeDocumentRequest(
                "Guide", "guide.pdf", "The Savings Account pays 3.25 percent."));

        verify(pgVector).storeVector(eq(99L), any(float[].class));
    }

    @Test
    void ingestSkipsPgVectorStoreWhenStoreIsAbsent() {
        KnowledgeDocumentRepository documents = mock(KnowledgeDocumentRepository.class);
        KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
        EmbeddingService embeddings = new MockEmbeddingService(new ObjectMapper());
        KnowledgeDocument savedDoc =
                new KnowledgeDocument("Guide", "guide.pdf", "The Savings Account pays 3.25 percent.");
        when(documents.save(any())).thenReturn(savedDoc);
        when(chunks.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // Null store = H2 default behaviour: ingestion still succeeds.
        KnowledgeDocumentService service =
                new KnowledgeDocumentService(documents, chunks, embeddings, null);
        service.ingest(new CreateKnowledgeDocumentRequest(
                "Guide", "guide.pdf", "The Savings Account pays 3.25 percent."));

        verify(chunks).save(any(KnowledgeChunk.class));
    }
}
