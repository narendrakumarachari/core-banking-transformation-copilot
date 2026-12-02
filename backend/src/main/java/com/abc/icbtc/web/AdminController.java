package com.abc.icbtc.web;

import com.abc.icbtc.service.KnowledgeDocumentService;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administration endpoints. Admin-only: {@code /api/v1/admin/**}
 * requires ADMINISTRATOR (see {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final KnowledgeDocumentService documentService;

    public AdminController(KnowledgeDocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * Starts a background re-embedding of every knowledge chunk and
     * returns 202 immediately — the work runs on the async executor, not
     * on the request thread. Use after the embedding implementation
     * changes; with the deterministic mock embedding it is a no-op
     * semantically. The future is intentionally not awaited here.
     */
    @PostMapping("/knowledge/reindex")
    public ResponseEntity<Map<String, String>> reindexKnowledge() {
        CompletableFuture<Integer> job = documentService.reindexAsync();
        job.exceptionally(ex -> null);
        return ResponseEntity.accepted()
                .body(Map.of("status", "STARTED",
                        "detail", "Knowledge reindex running in the background"));
    }
}
