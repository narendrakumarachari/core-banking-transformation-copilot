package com.abc.icbtc.web;

import com.abc.icbtc.service.ValidationService;
import com.abc.icbtc.web.dto.RunValidationRequest;
import com.abc.icbtc.web.dto.ValidationRunResponse;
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
 * Demo-validation harness. Runs execute
 * the application's generated test cases against the live banking domain
 * inside a single rolled-back transaction, so demo data is never mutated.
 */
@RestController
@RequestMapping("/api/v1/validations")
public class ValidationController {

    private final ValidationService validationService;

    public ValidationController(ValidationService validationService) {
        this.validationService = validationService;
    }

    @PostMapping("/run")
    public ResponseEntity<ValidationRunResponse> run(
            @Valid @RequestBody RunValidationRequest request) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(validationService.run(request.applicationName(), username));
    }

    @GetMapping("/runs")
    public ResponseEntity<Page<ValidationRunResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(validationService.list(pageable));
    }

    @GetMapping("/runs/{id}")
    public ResponseEntity<ValidationRunResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(validationService.get(id));
    }
}
