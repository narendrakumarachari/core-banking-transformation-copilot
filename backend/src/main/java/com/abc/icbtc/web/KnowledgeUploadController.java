package com.abc.icbtc.web;

import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.DocumentExtractionService;
import com.abc.icbtc.service.KnowledgeDocumentService;
import com.abc.icbtc.service.KnowledgeFeedbackService;
import com.abc.icbtc.web.dto.FeedbackRequest;
import com.abc.icbtc.web.dto.FeedbackResponse;
import com.abc.icbtc.web.dto.KnowledgeDocumentResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Knowledge-document upload/extraction and answer feedback (B2/M3, gap
 * Uploaded documents go through the same chunk + embed
 * ingestion path as text documents; feedback attaches to a persisted ask
 * record (see the additive {@code askId} on the ask response).
 */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeUploadController {

    private final DocumentExtractionService extractionService;
    private final KnowledgeDocumentService documentService;
    private final KnowledgeFeedbackService feedbackService;
    private final AuditService auditService;

    public KnowledgeUploadController(DocumentExtractionService extractionService,
                                     KnowledgeDocumentService documentService,
                                     KnowledgeFeedbackService feedbackService,
                                     AuditService auditService) {
        this.extractionService = extractionService;
        this.documentService = documentService;
        this.feedbackService = feedbackService;
        this.auditService = auditService;
    }

    /**
     * Uploads a document (.txt/.md/.java/.cob/.cbl/.sql/.pdf/.docx/.xlsx),
     * extracts its text (capped at 50,000 characters) and ingests it into
     * the knowledge base. Returns the created document in the same shape
     * as POST /api/v1/knowledge/documents.
     */
    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<KnowledgeDocumentResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String visibility) {
        String filename = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String resolvedTitle = title == null || title.isBlank()
                ? filename.replaceAll("\\.[^.]+$", "") : title;
        String resolvedSource = source == null || source.isBlank()
                ? "upload:" + filename : source;
        String text = extractionService.extract(file);
        KnowledgeDocumentResponse created = documentService.ingestUpload(
                resolvedTitle, resolvedSource, text, visibility);
        auditService.record(currentUsername(), "DOCUMENT_INGEST",
                "Uploaded and ingested document \"" + created.title() + "\" from " + resolvedSource);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/feedback")
    public ResponseEntity<FeedbackResponse> submitFeedback(
            @Valid @RequestBody FeedbackRequest request) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(feedbackService.submit(request, username));
    }

    @GetMapping("/feedback")
    public ResponseEntity<Page<FeedbackResponse>> listFeedback(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(feedbackService.list(pageable));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
