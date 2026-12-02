package com.abc.icbtc.web;

import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.web.dto.ApplicationSummary;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Legacy application inventory (authenticated, any role). */
@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {

    private final ApplicationInventoryService inventoryService;

    public ApplicationController(ApplicationInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public ResponseEntity<List<ApplicationSummary>> listApplications() {
        return ResponseEntity.ok(inventoryService.listApplications());
    }
}
