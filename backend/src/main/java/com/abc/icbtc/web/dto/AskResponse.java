package com.abc.icbtc.web.dto;

import java.util.List;

/**
 * An answer from the Knowledge Assistant. Always labelled with the
 * provider/model that produced it and the disclaimer that it is a demo
 * answer, unverified until a human checks it against the cited sources.
 * {@code askId} is the id of the persisted ask record, so feedback can be
 * attached to this answer; it is additive — no other field changed.
 * {@code grounding} reports the deterministic faithfulness check:
 * the share of answer sentences supported by the cited sources and the
 * sentences that are not.
 */
public record AskResponse(
        String answer,
        List<CitationResponse> citations,
        double confidence,
        String provider,
        String model,
        String disclaimer,
        Long askId,
        Grounding grounding) {

    /** Faithfulness check result. */
    public record Grounding(double faithfulness, int checkedSentences, int supportedSentences,
                            List<String> unsupportedSentences, boolean grounded, int retrievedChunks,
                            int citedChunks) {
    }

    public AskResponse(String answer, List<CitationResponse> citations, double confidence, String provider,
                       String model, String disclaimer, Long askId) {
        this(answer, citations, confidence, provider, model, disclaimer, askId, null);
    }
}
