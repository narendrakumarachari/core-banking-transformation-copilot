package com.abc.icbtc.web;

import com.abc.icbtc.service.TestCaseService;
import com.abc.icbtc.web.dto.RejectRequest;
import com.abc.icbtc.web.dto.TestCaseResponse;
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
 * Test-case review endpoints. Listing and reading are open to any
 * authenticated user; approve/reject are restricted by SecurityConfig to
 * ADMINISTRATOR, SOLUTION_ARCHITECT and PROJECT_MANAGER.
 */
@RestController
@RequestMapping("/api/v1/test-cases")
public class TestCaseController {

    private final TestCaseService testCaseService;

    public TestCaseController(TestCaseService testCaseService) {
        this.testCaseService = testCaseService;
    }

    @GetMapping
    public ResponseEntity<Page<TestCaseResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(testCaseService.list(pageable, status, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TestCaseResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(testCaseService.get(id));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<TestCaseResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(testCaseService.approve(id, currentUsername()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<TestCaseResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest request) {
        return ResponseEntity.ok(
                testCaseService.reject(id, currentUsername(), request.reason()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
