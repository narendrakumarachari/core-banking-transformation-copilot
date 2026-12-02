package com.abc.icbtc.web;

import com.abc.icbtc.service.RiskItemService;
import com.abc.icbtc.web.dto.RiskItemResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Per-risk record read endpoints. The aggregate risk endpoint stays unchanged. */
@RestController
@RequestMapping("/api/v1/risk-items")
public class RiskItemController {

    private final RiskItemService riskItemService;

    public RiskItemController(RiskItemService riskItemService) {
        this.riskItemService = riskItemService;
    }

    @GetMapping
    public ResponseEntity<Page<RiskItemResponse>> list(
            @RequestParam(required = false) String applicationName,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(riskItemService.list(pageable, applicationName));
    }
}
