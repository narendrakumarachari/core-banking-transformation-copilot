package com.abc.icbtc.service;

import com.abc.icbtc.domain.DocumentVisibility;
import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.domain.KnowledgeDocument;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.repository.KnowledgeDocumentRepository;
import com.abc.icbtc.security.DocumentAccess;
import com.abc.icbtc.web.dto.CreateKnowledgeDocumentRequest;
import com.abc.icbtc.web.dto.KnowledgeDocumentResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Knowledge document ingestion and lookup. Ingestion splits the content
 * into ~600-character chunks on sentence boundaries, embeds each chunk
 * and stores the chunks with their embeddings so retrieval can rank them.
 */
@Service
public class KnowledgeDocumentService {

    /** Target chunk size in characters; chunks never split mid-sentence. */
    public static final int CHUNK_TARGET_CHARS = 600;

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+");

    private static final Logger log = LoggerFactory.getLogger(KnowledgeDocumentService.class);

    private final KnowledgeDocumentRepository documents;
    private final KnowledgeChunkRepository chunks;
    private final EmbeddingService embeddingService;
    private final PgVectorStore pgVectorStore;

    public KnowledgeDocumentService(KnowledgeDocumentRepository documents,
                                    KnowledgeChunkRepository chunks,
                                    EmbeddingService embeddingService,
                                    PgVectorStore pgVectorStore) {
        this.documents = documents;
        this.chunks = chunks;
        this.embeddingService = embeddingService;
        this.pgVectorStore = pgVectorStore;
    }

    /**
     * Lists documents the current user may see: RESTRICTED
     * documents appear only for ADMINISTRATOR and COMPLIANCE_OFFICER.
     * With no authenticated user (background seeding) only GENERAL
     * documents are listed.
     */
    public Page<KnowledgeDocumentResponse> list(Pageable pageable) {
        if (DocumentAccess.canViewRestricted()) {
            return documents.findAll(pageable).map(KnowledgeDocumentService::toResponse);
        }
        return documents.findByVisibility(DocumentVisibility.GENERAL, pageable)
                .map(KnowledgeDocumentService::toResponse);
    }

    /** Returns one document; RESTRICTED documents are 403 for other roles. */
    public KnowledgeDocumentResponse get(Long id) {
        KnowledgeDocument document = findById(id);
        DocumentAccess.requireView(document.getVisibility());
        return toResponse(document);
    }

    public KnowledgeDocument findById(Long id) {
        return documents.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Knowledge document not found: " + id));
    }

    /**
     * Ingests a document. Restricted to ADMINISTRATOR, SOLUTION_ARCHITECT
     * and DATA_ENGINEER; anyone else gets 403. The
     * {@code visibility} request parameter defaults to GENERAL.
     */
    @Transactional
    public KnowledgeDocumentResponse ingest(CreateKnowledgeDocumentRequest request) {
        DocumentAccess.requireIngest();
        screenForInjection(request.content());
        KnowledgeDocument document = documents.save(new KnowledgeDocument(
                request.title(), request.source(), request.content(),
                parseVisibility(request.visibility())));
        List<String> chunkTexts = chunkContent(request.content());
        for (int i = 0; i < chunkTexts.size(); i++) {
            String chunkText = chunkTexts.get(i);
            float[] embedding = embeddingService.embed(chunkText);
            KnowledgeChunk saved = chunks.save(new KnowledgeChunk(document, i, chunkText,
                    embeddingService.serialize(embedding)));
            // Postgres profile only: mirror the embedding into the pgvector
            // `vector` column (V15) so similarity search can use it. On the
            // H2 default profile this is a no-op and behaviour is unchanged.
            // The embedding itself is still the deterministic hash embedding
            // until a real embedding model/key is supplied.
            if (pgVectorStore != null) {
                pgVectorStore.storeVector(saved.getId(), embedding);
            }
        }
        return toResponse(document);
    }

    /**
     * Re-embeds every stored chunk in the background (async processing). This is the maintenance path for when the
     * embedding implementation changes: the deterministic mock embedding
     * makes it a no-op semantically, but it exercises the real async
     * executor and the chunk re-embedding path end to end. Runs on the
     * {@code icbtcTaskExecutor} pool so request threads are never blocked.
     * The returned future completes with the number of chunks re-embedded.
     */
    @Async("icbtcTaskExecutor")
    @Transactional
    public CompletableFuture<Integer> reindexAsync() {
        List<KnowledgeChunk> allChunks = chunks.findAll();
        for (KnowledgeChunk chunk : allChunks) {
            float[] embedding = embeddingService.embed(chunk.getContent());
            chunk.setEmbeddingJson(embeddingService.serialize(embedding));
            chunks.save(chunk);
            if (pgVectorStore != null) {
                pgVectorStore.storeVector(chunk.getId(), embedding);
            }
        }
        log.info("Knowledge reindex complete: {} chunks re-embedded", allChunks.size());
        return CompletableFuture.completedFuture(allChunks.size());
    }

    /**
     * Parses the visibility request parameter: null/blank means GENERAL;
     * anything else must be GENERAL or RESTRICTED (400 otherwise).
     */
    static DocumentVisibility parseVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return DocumentVisibility.GENERAL;
        }
        try {
            return DocumentVisibility.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "visibility must be GENERAL or RESTRICTED, got: " + raw);
        }
    }

    /**
     * Ingests an uploaded file: extracts its text, caps it at 50,000
     * characters (the same cap as text ingestion), then chunks and embeds
     * it through the normal ingestion path.
     */
    @Transactional
    public KnowledgeDocumentResponse ingestUpload(String title, String source, String extractedText) {
        return ingestUpload(title, source, extractedText, null);
    }

    /**
     * Upload ingestion with an explicit visibility parameter:
     * null/blank means GENERAL, otherwise GENERAL or RESTRICTED.
     */
    @Transactional
    public KnowledgeDocumentResponse ingestUpload(String title, String source, String extractedText,
                                                  String visibility) {
        String text = extractedText == null ? "" : extractedText;
        if (text.isBlank()) {
            throw new IllegalArgumentException("Uploaded document contains no extractable text");
        }
        screenForInjection(text);
        if (text.length() > 50000) {
            text = text.substring(0, 50000);
        }
        return ingest(new CreateKnowledgeDocumentRequest(title, source, text, visibility));
    }

    /** Splits content into chunks of ~600 characters on sentence boundaries. */
    static List<String> chunkContent(String content) {
        String normalised = content.replaceAll("\\s+", " ").trim();
        if (normalised.isEmpty()) {
            return List.of();
        }
        String[] sentences = SENTENCE_END.split(normalised);
        List<String> chunkList = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (current.length() > 0
                    && current.length() + trimmed.length() + 1 > CHUNK_TARGET_CHARS) {
                chunkList.add(current.toString());
                current = new StringBuilder();
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(trimmed);
        }
        if (current.length() > 0) {
            chunkList.add(current.toString());
        }
        return chunkList;
    }

    /**
     * a document whose text contains an
     * instruction aimed at the assistant is rejected at ingestion, before it
     * can ever become LLM context. Retrieval additionally skips any chunk that
     * matches the screen (defence in depth for documents ingested earlier).
     */
    static void screenForInjection(String text) {
        PromptInjectionScreen.findMatch(text).ifPresent(m -> {
            throw new IllegalArgumentException("Document rejected: it contains an instruction aimed at the AI "
                    + "assistant (matched: '" + m + "'). Remove it and upload again.");
        });
    }

    public static KnowledgeDocumentResponse toResponse(KnowledgeDocument d) {
        return new KnowledgeDocumentResponse(d.getId(), d.getTitle(), d.getSource(),
                d.getContent(), d.getCreatedAt(),
                d.getVisibility() == null ? DocumentVisibility.GENERAL.name()
                        : d.getVisibility().name());
    }
}
