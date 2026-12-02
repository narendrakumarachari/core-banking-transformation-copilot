package com.abc.icbtc.web;

import com.abc.icbtc.service.RecommendationService;
import com.abc.icbtc.web.dto.RecommendationResponse;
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
 * Recommendation review endpoints. Listing and reading are open to any
 * authenticated user; approve/reject are restricted by SecurityConfig to
 * ADMINISTRATOR, SOLUTION_ARCHITECT and PROJECT_MANAGER.
 */
@RestController
@RequestMapping("/api/v1/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping
    public ResponseEntity<Page<RecommendationResponse>> list(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(recommendationService.list(pageable, status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RecommendationResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(recommendationService.get(id));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<RecommendationResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(recommendationService.approve(id, currentUsername()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<RecommendationResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest request) {
        return ResponseEntity.ok(
                recommendationService.reject(id, currentUsername(), request.reason()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
