package com.abc.icbtc.web.dto;

import java.time.Instant;

/**
 * One knowledge document, as returned by the API. {@code visibility} is an
 * additive field: GENERAL or RESTRICTED.
 */
public record KnowledgeDocumentResponse(
        Long id,
        String title,
        String source,
        String content,
        Instant createdAt,
        String visibility) {
}
