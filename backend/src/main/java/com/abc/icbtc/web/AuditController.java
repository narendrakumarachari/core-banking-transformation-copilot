package com.abc.icbtc.web;

import com.abc.icbtc.service.AuditChainVerification;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.web.dto.AuditEventResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Audit history. Access is restricted by the security configuration to
 * ADMINISTRATOR and COMPLIANCE_OFFICER.
 */
@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<Page<AuditEventResponse>> listAuditEvents(
            @PageableDefault(size = 20) Pageable pageable) {
        Page<AuditEventResponse> page = auditService.findAll(pageable)
                .map(event -> new AuditEventResponse(
                        event.getId(), event.getUsername(), event.getAction(),
                        event.getDetails(), event.getCreatedAt()));
        return ResponseEntity.ok(page);
    }

    /** Re-computes the tamper-evident hash chain over every audit row. */
    @GetMapping("/verify")
    public ResponseEntity<AuditChainVerification> verifyChain() {
        return ResponseEntity.ok(auditService.verifyChain());
    }
}
