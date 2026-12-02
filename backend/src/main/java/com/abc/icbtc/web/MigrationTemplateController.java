package com.abc.icbtc.web;

import com.abc.icbtc.service.MigrationTemplateService;
import com.abc.icbtc.web.dto.GenerateTemplateRequest;
import com.abc.icbtc.web.dto.MigrationTemplateResponse;
import jakarta.validation.Valid;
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
 * Migration code templates. Generated templates
 * are unvalidated by construction — they carry the "Generated template —
 * review before use" header and are never applied automatically.
 */
@RestController
@RequestMapping("/api/v1/migration/code-templates")
public class MigrationTemplateController {

    private final MigrationTemplateService templateService;

    public MigrationTemplateController(MigrationTemplateService templateService) {
        this.templateService = templateService;
    }

    @PostMapping
    public ResponseEntity<MigrationTemplateResponse> generate(
            @Valid @RequestBody GenerateTemplateRequest request) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(templateService.generate(request, username));
    }

    @GetMapping("/{applicationName}")
    public ResponseEntity<MigrationTemplateResponse> latest(
            @PathVariable String applicationName) {
        return ResponseEntity.ok(templateService.latest(applicationName));
    }
}
