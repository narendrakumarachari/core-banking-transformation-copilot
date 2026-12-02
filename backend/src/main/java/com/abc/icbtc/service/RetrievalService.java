package com.abc.icbtc.service;

import com.abc.icbtc.domain.DocumentVisibility;
import com.abc.icbtc.domain.KnowledgeChunk;
import com.abc.icbtc.repository.KnowledgeChunkRepository;
import com.abc.icbtc.security.DocumentAccess;
import com.abc.icbtc.service.llm.RetrievedChunk;
import com.abc.icbtc.service.llm.Tokenizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Retrieves the most relevant knowledge chunks for a question.
 *
 * <p>Score = 0.7 × cosine similarity + 0.3 × keyword overlap (fraction of
 * the question's content tokens that appear in the chunk). The top 4 chunks
 * above the minimum relevance threshold are returned; below the threshold
 * nothing is returned, so the assistant can honestly say no relevant source
 * was found instead of citing something unrelated.
 *
 * <p>Two retrieval paths, same scoring:
 * <ul>
 *   <li>Postgres profile: pgvector similarity search — the database ranks
 *       candidates with the {@code <=>} cosine-distance operator
 *       ({@link PgVectorStore}), then the candidates are re-scored here
 *       with the blend above. The database only narrows the candidate set;
 *       it never decides citability on its own.
 *   <li>H2 default profile: the original in-memory scan over all chunks.
 * </ul>
 * Embeddings are the deterministic hash embeddings in both paths (see
 * {@link MockEmbeddingService}) — pgvector changes where similarity is
 * computed, not what is embedded.
 *
 * <p>Optional metadata filters ({@link RetrievalFilter}: documentId,
 * source) are applied in the pgvector query on Postgres and in the
 * in-memory scan on H2, so filtering behaves identically on both profiles.
 *
 * <p>RESTRICTED documents are retrievable only for
 * ADMINISTRATOR and COMPLIANCE_OFFICER. Chunks of restricted documents
 * are dropped from the candidate set on both paths — before scoring, so
 * a restricted chunk can never be cited to a user who may not see it.
 */
@Service
public class RetrievalService {

    /** Minimum combined score for a chunk to be citable. */
    public static final double MIN_SCORE = 0.10;

    /** Maximum chunks returned per question. */
    public static final int TOP_K = 4;

    private static final double COSINE_WEIGHT = 0.7;
    private static final double OVERLAP_WEIGHT = 0.3;
    private static final int EXCERPT_CHARS = 200;

    private final KnowledgeChunkRepository chunks;
    private final EmbeddingService embeddingService;
    private final PgVectorStore pgVectorStore;

    public RetrievalService(KnowledgeChunkRepository chunks, EmbeddingService embeddingService,
                            PgVectorStore pgVectorStore) {
        this.chunks = chunks;
        this.embeddingService = embeddingService;
        this.pgVectorStore = pgVectorStore;
    }

    /** Retrieves the top chunks for a question, with no metadata filter. */
    @Transactional(readOnly = true)
    public List<RetrievedChunk> retrieve(String question) {
        return retrieve(question, RetrievalFilter.none());
    }

    /** Retrieves the top chunks for a question, applying the given metadata filter. */
    @Transactional(readOnly = true)
    public List<RetrievedChunk> retrieve(String question, RetrievalFilter filter) {
        RetrievalFilter effectiveFilter = filter == null ? RetrievalFilter.none() : filter;
        float[] questionVector = embeddingService.embed(question);
        Set<String> questionTokens = Tokenizer.tokenSet(question);
        List<RetrievedChunk> scored = new ArrayList<>();
        boolean includeRestricted = DocumentAccess.canViewRestricted();
        if (pgVectorStore != null && pgVectorStore.isEnabled()) {
            scorePgVectorCandidates(questionVector, questionTokens, effectiveFilter,
                    includeRestricted, scored);
        } else {
            scoreInMemoryCandidates(questionVector, questionTokens, effectiveFilter,
                    includeRestricted, scored);
        }
        scored.sort((a, b) -> Double.compare(b.score(), a.score()));
        return scored.subList(0, Math.min(TOP_K, scored.size()));
    }

    private void scorePgVectorCandidates(float[] questionVector, Set<String> questionTokens,
                                         RetrievalFilter filter, boolean includeRestricted,
                                         List<RetrievedChunk> scored) {
        for (PgVectorStore.PgVectorRow row : pgVectorStore.search(
                questionVector, filter, PgVectorQuery.CANDIDATE_LIMIT)) {
            if (!includeRestricted && isRestrictedDocument(row.chunkId())) {
                continue;
            }
            // Stored vectors are L2-normalised, so cosine similarity is
            // 1 - cosine distance as returned by the <=> operator.
            double cosine = clamp01(1.0 - row.distance());
            addIfRelevant(row.chunkId(), row.documentId(), row.documentTitle(), row.source(),
                    row.content(), cosine, questionTokens, scored);
        }
    }

    /**
     * Whether the chunk belongs to a RESTRICTED document. The pgvector row
     * carries no visibility, so it is looked up from the chunk itself.
     * A chunk that cannot be found (only possible in mocked tests — a
     * pgvector row provably came from a stored chunk) is treated as
     * visible so retrieval does not silently lose candidates.
     */
    private boolean isRestrictedDocument(long chunkId) {
        return chunks.findById(chunkId)
                .map(chunk -> chunk.getDocument().getVisibility() == DocumentVisibility.RESTRICTED)
                .orElse(false);
    }

    private void scoreInMemoryCandidates(float[] questionVector, Set<String> questionTokens,
                                         RetrievalFilter filter, boolean includeRestricted,
                                         List<RetrievedChunk> scored) {
        for (KnowledgeChunk chunk : chunks.findAll()) {
            if (!includeRestricted
                    && chunk.getDocument().getVisibility() == DocumentVisibility.RESTRICTED) {
                continue;
            }
            if (filter.documentId() != null
                    && !filter.documentId().equals(chunk.getDocument().getId())) {
                continue;
            }
            if (filter.source() != null && !filter.source().equals(chunk.getDocument().getSource())) {
                continue;
            }
            float[] chunkVector = embeddingService.deserialize(chunk.getEmbeddingJson());
            double cosine = cosine(questionVector, chunkVector);
            addIfRelevant(chunk.getId(), chunk.getDocument().getId(),
                    chunk.getDocument().getTitle(), chunk.getDocument().getSource(),
                    chunk.getContent(), cosine, questionTokens, scored);
        }
    }

    private static boolean sharesConcept(Set<String> questionTokens, String content) {
        Set<String> questionConcepts = new java.util.HashSet<>();
        for (String t : questionTokens) {
            String c = com.abc.icbtc.service.ai.BankingLexicon.conceptOf(t);
            if (c != null) {
                questionConcepts.add(c);
            }
        }
        if (questionConcepts.isEmpty()) {
            return false;
        }
        for (String t : Tokenizer.tokenSet(content)) {
            if (questionConcepts.contains(com.abc.icbtc.service.ai.BankingLexicon.conceptOf(t))) {
                return true;
            }
        }
        return false;
    }

    private void addIfRelevant(long chunkId, long documentId, String documentTitle, String source,
                               String content, double cosine, Set<String> questionTokens,
                               List<RetrievedChunk> scored) {
        if (PromptInjectionScreen.findMatch(content).isPresent()) {
            return; // Never hand an injection-bearing chunk to the LLM.
        }
        double overlap = overlap(questionTokens, content);
        if (overlap == 0.0 && !sharesConcept(questionTokens, content)) {
            // No shared word and no shared banking concept: any cosine score is
            // hash-collision noise, so the chunk is not relevant.
            return;
        }
        double score = COSINE_WEIGHT * cosine + OVERLAP_WEIGHT * overlap;
        if (score >= MIN_SCORE) {
            String excerpt = content;
            if (excerpt.length() > EXCERPT_CHARS) {
                excerpt = excerpt.substring(0, EXCERPT_CHARS).trim() + "…";
            }
            scored.add(new RetrievedChunk(chunkId, documentId, documentTitle, source,
                    excerpt, round(score), content));
        }
    }

    private double overlap(Set<String> questionTokens, String chunkContent) {
        if (questionTokens.isEmpty()) {
            return 0.0;
        }
        Set<String> chunkTokens = Tokenizer.tokenSet(chunkContent);
        long shared = questionTokens.stream().filter(chunkTokens::contains).count();
        return (double) shared / questionTokens.size();
    }

    private double cosine(float[] a, float[] b) {
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
        }
        return dot;
    }

    private double clamp01(double value) {
        return Math.min(1.0, Math.max(0.0, value));
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
