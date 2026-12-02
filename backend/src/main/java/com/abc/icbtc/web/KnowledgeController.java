package com.abc.icbtc.web;

import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.KnowledgeAssistantService;
import com.abc.icbtc.service.KnowledgeDocumentService;
import com.abc.icbtc.web.dto.AskRequest;
import com.abc.icbtc.web.dto.AskResponse;
import com.abc.icbtc.web.dto.CreateKnowledgeDocumentRequest;
import com.abc.icbtc.web.dto.KnowledgeDocumentResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Knowledge Assistant (ask) and knowledge document management. */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final KnowledgeAssistantService assistantService;
    private final KnowledgeDocumentService documentService;
    private final AuditService auditService;

    public KnowledgeController(KnowledgeAssistantService assistantService,
                               KnowledgeDocumentService documentService,
                               AuditService auditService) {
        this.assistantService = assistantService;
        this.documentService = documentService;
        this.auditService = auditService;
    }

    @PostMapping("/ask")
    public ResponseEntity<AskResponse> ask(@Valid @RequestBody AskRequest request) {
        AskResponse response = assistantService.ask(request.question());
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        String preview = request.question().length() > 120
                ? request.question().substring(0, 120) + "…"
                : request.question();
        auditService.record(username, "KNOWLEDGE_ASK", "Asked: " + preview);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/documents")
    public ResponseEntity<Page<KnowledgeDocumentResponse>> listDocuments(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(documentService.list(pageable));
    }

    @GetMapping("/documents/{id}")
    public ResponseEntity<KnowledgeDocumentResponse> getDocument(@PathVariable Long id) {
        return ResponseEntity.ok(documentService.get(id));
    }

    @PostMapping("/documents")
    public ResponseEntity<KnowledgeDocumentResponse> ingest(
            @Valid @RequestBody CreateKnowledgeDocumentRequest request) {
        KnowledgeDocumentResponse created = documentService.ingest(request);
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        auditService.record(username, "DOCUMENT_INGEST",
                "Ingested document \"" + created.title() + "\" from " + request.source());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
