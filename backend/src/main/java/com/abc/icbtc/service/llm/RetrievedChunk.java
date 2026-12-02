package com.abc.icbtc.service.llm;

/**
 * One chunk retrieved for a question, with its relevance score.
 *
 * <p>{@code excerpt} is the short preview shown in citations; {@code content}
 * is the full chunk text, which is what a real LLM must be grounded on
 * (the model previously saw only the 200-character preview).
 */
public record RetrievedChunk(
        Long chunkId,
        Long documentId,
        String documentTitle,
        String source,
        String excerpt,
        double score,
        String content) {

    /** Compatibility constructor: when only a preview exists, it is also the content. */
    public RetrievedChunk(Long chunkId, Long documentId, String documentTitle, String source,
                          String excerpt, double score) {
        this(chunkId, documentId, documentTitle, source, excerpt, score, excerpt);
    }

    /** Full chunk text for grounding the model; falls back to the excerpt. */
    @Override
    public String content() {
        return content == null || content.isBlank() ? excerpt : content;
    }
}
