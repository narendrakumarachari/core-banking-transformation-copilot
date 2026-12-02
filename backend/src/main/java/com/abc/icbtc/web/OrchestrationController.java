package com.abc.icbtc.web;

import com.abc.icbtc.service.orchestration.Orchestrator;
import com.abc.icbtc.web.dto.OrchestrateRequest;
import com.abc.icbtc.web.dto.OrchestrateResponse;
import com.abc.icbtc.web.dto.OrchestrationRunResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Central orchestration endpoints. Authenticated by the
 * SecurityConfig default — no endpoint here is public, and the
 * orchestrator never approves anything.
 */
@RestController
@RequestMapping("/api/v1/orchestrate")
public class OrchestrationController {

    private final Orchestrator orchestrator;

    public OrchestrationController(Orchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @PostMapping
    public ResponseEntity<OrchestrateResponse> orchestrate(
            @Valid @RequestBody OrchestrateRequest request) {
        OrchestrateResponse response = orchestrator.orchestrate(
                request.request(), request.applicationName(), request.topic(),
                currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/runs")
    public ResponseEntity<Page<OrchestrationRunResponse>> listRuns(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(orchestrator.listRuns(pageable));
    }

    @GetMapping("/runs/{id}")
    public ResponseEntity<OrchestrationRunResponse> getRun(@PathVariable Long id) {
        return ResponseEntity.ok(orchestrator.getRun(id));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
