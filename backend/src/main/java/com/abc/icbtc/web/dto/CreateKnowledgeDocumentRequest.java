package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Inbound payload for ingesting a knowledge document. {@code visibility}
 * is optional and defaults to GENERAL; when given it must be GENERAL or
 * RESTRICTED. RESTRICTED documents are visible only to
 * ADMINISTRATOR and COMPLIANCE_OFFICER.
 */
public record CreateKnowledgeDocumentRequest(
        @NotBlank(message = "Title must not be blank")
        @Size(max = 200) String title,
        @NotBlank(message = "Source must not be blank")
        @Size(max = 200) String source,
        @NotBlank(message = "Content must not be blank")
        @Size(max = 50000, message = "Content must be at most 50000 characters")
        String content,
        String visibility) {

    /** Backwards-compatible constructor for callers that omit visibility. */
    public CreateKnowledgeDocumentRequest(String title, String source, String content) {
        this(title, source, content, null);
    }
}
