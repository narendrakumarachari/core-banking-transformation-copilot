package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One chunk of a {@link KnowledgeDocument}, produced by splitting the
 * document on sentence boundaries (~600 characters per chunk).
 *
 * <p>{@code embeddingJson} is a JSON array of 384 floats: a deterministic,
 * hash-based embedding from the mock embedding service. It is
 * not a real model embedding; a real embedding provider can replace it
 * later behind the {@code EmbeddingService} interface.
 */
@Entity
@Table(name = "knowledge_chunks")
public class KnowledgeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private KnowledgeDocument document;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "embedding_json", nullable = false, columnDefinition = "TEXT")
    private String embeddingJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected KnowledgeChunk() {
        // JPA
    }

    public KnowledgeChunk(KnowledgeDocument document, int chunkIndex, String content,
                          String embeddingJson) {
        this.document = document;
        this.chunkIndex = chunkIndex;
        this.content = content;
        this.embeddingJson = embeddingJson;
    }

    public Long getId() {
        return id;
    }

    public KnowledgeDocument getDocument() {
        return document;
    }

    public int getChunkIndex() {
        return chunkIndex;
    }

    public String getContent() {
        return content;
    }

    public String getEmbeddingJson() {
        return embeddingJson;
    }

    /** reindexing replaces a chunk's embedding in place. */
    public void setEmbeddingJson(String embeddingJson) {
        this.embeddingJson = embeddingJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
