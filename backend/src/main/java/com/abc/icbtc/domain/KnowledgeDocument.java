package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A knowledge-base document for the Knowledge Assistant.
 * Synthetic ABC Bank documentation only — fictional product guides,
 * workflows and policies. The document is split into
 * {@link KnowledgeChunk}s at ingestion time; answers are always
 * extractive over those chunks, never free-form invention.
 */
@Entity
@Table(name = "knowledge_documents")
public class KnowledgeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 200)
    private String source;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /**
     * Who may see this document. GENERAL is visible to
     * every authenticated user; RESTRICTED only to ADMINISTRATOR and
     * COMPLIANCE_OFFICER. Defaults to GENERAL; see Flyway
     * V14__document_visibility.sql.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DocumentVisibility visibility = DocumentVisibility.GENERAL;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected KnowledgeDocument() {
        // JPA
    }

    public KnowledgeDocument(String title, String source, String content) {
        this(title, source, content, DocumentVisibility.GENERAL);
    }

    public KnowledgeDocument(String title, String source, String content,
                             DocumentVisibility visibility) {
        this.title = title;
        this.source = source;
        this.content = content;
        this.visibility = visibility == null ? DocumentVisibility.GENERAL : visibility;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSource() {
        return source;
    }

    public String getContent() {
        return content;
    }

    public DocumentVisibility getVisibility() {
        return visibility;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
