package com.abc.icbtc.web.dto;

/** One cited source chunk behind an answer. */
public record CitationResponse(
        Long chunkId,
        Long documentId,
        String documentTitle,
        String source,
        String excerpt,
        double score) {
}
