package com.abc.icbtc.web;

import com.abc.icbtc.service.ApiPlanService;
import com.abc.icbtc.web.dto.ApiPlanResponse;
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
 * API-plan review endpoints. Listing and reading are open to any
 * authenticated user; approve/reject are restricted by SecurityConfig to
 * ADMINISTRATOR, SOLUTION_ARCHITECT and PROJECT_MANAGER.
 */
@RestController
@RequestMapping("/api/v1/api-plans")
public class ApiPlanController {

    private final ApiPlanService planService;

    public ApiPlanController(ApiPlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public ResponseEntity<Page<ApiPlanResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(planService.list(pageable, status, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiPlanResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(planService.get(id));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiPlanResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(planService.approve(id, currentUsername()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiPlanResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest request) {
        return ResponseEntity.ok(
                planService.reject(id, currentUsername(), request.reason()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
