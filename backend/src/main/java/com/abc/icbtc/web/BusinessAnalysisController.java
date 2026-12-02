package com.abc.icbtc.web;

import com.abc.icbtc.service.BusinessAnalysisService;
import com.abc.icbtc.web.dto.BusinessAnalysisResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Business-analysis read endpoints. Analyses are informational — there is
 * no approve/reject. The run endpoint lives with the other agent runs in
 * {@link SpecialistAgentsController}.
 */
@RestController
@RequestMapping("/api/v1/business-analyses")
public class BusinessAnalysisController {

    private final BusinessAnalysisService analysisService;

    public BusinessAnalysisController(BusinessAnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @GetMapping
    public ResponseEntity<Page<BusinessAnalysisResponse>> list(
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(analysisService.list(pageable, applicationName));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BusinessAnalysisResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(analysisService.get(id));
    }
}
