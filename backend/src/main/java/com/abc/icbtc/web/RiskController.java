package com.abc.icbtc.web;

import com.abc.icbtc.service.RiskAssessmentService;
import com.abc.icbtc.web.dto.RiskAssessmentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Risk-assessment read endpoints (assessments are read-only facts). */
@RestController
@RequestMapping("/api/v1/risks")
public class RiskController {

    private final RiskAssessmentService riskService;

    public RiskController(RiskAssessmentService riskService) {
        this.riskService = riskService;
    }

    @GetMapping
    public ResponseEntity<Page<RiskAssessmentResponse>> list(
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(riskService.list(pageable, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RiskAssessmentResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(riskService.get(id));
    }
}
