package com.abc.icbtc.web;

import com.abc.icbtc.service.ReadinessAssessmentService;
import com.abc.icbtc.web.dto.ReadinessAssessmentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Readiness-assessment read endpoints (assessments are read-only facts). */
@RestController
@RequestMapping("/api/v1/readiness")
public class ReadinessController {

    private final ReadinessAssessmentService readinessService;

    public ReadinessController(ReadinessAssessmentService readinessService) {
        this.readinessService = readinessService;
    }

    @GetMapping
    public ResponseEntity<Page<ReadinessAssessmentResponse>> list(
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(readinessService.list(pageable, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReadinessAssessmentResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(readinessService.get(id));
    }
}
