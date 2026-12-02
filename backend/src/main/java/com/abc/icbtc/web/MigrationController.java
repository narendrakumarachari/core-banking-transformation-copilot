package com.abc.icbtc.web;

import com.abc.icbtc.service.MigrationMappingService;
import com.abc.icbtc.web.dto.ClarificationRequest;
import com.abc.icbtc.web.dto.MigrationMappingResponse;
import com.abc.icbtc.web.dto.RejectRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Migration-mapping review endpoints. Listing and reading are open to any
 * authenticated user; approve/reject are restricted by SecurityConfig to
 * ADMINISTRATOR, SOLUTION_ARCHITECT and PROJECT_MANAGER.
 */
@RestController
@RequestMapping("/api/v1/migration/mappings")
public class MigrationController {

    private final MigrationMappingService mappingService;

    public MigrationController(MigrationMappingService mappingService) {
        this.mappingService = mappingService;
    }

    @GetMapping
    public ResponseEntity<Page<MigrationMappingResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(mappingService.list(pageable, status, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MigrationMappingResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(mappingService.get(id));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<MigrationMappingResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(mappingService.approve(id, currentUsername()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<MigrationMappingResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest request) {
        return ResponseEntity.ok(
                mappingService.reject(id, currentUsername(), request.reason()));
    }

    /** Sends a mapping back for clarification. */
    @PostMapping("/{id}/request-clarification")
    public ResponseEntity<MigrationMappingResponse> requestClarification(
            @PathVariable Long id,
            @Valid @RequestBody ClarificationRequest request) {
        return ResponseEntity.ok(
                mappingService.requestClarification(id, currentUsername(), request.reason()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
