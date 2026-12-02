package com.abc.icbtc.web;

import com.abc.icbtc.domain.ApprovalDelegation;
import com.abc.icbtc.service.ApprovalService;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.DelegationService;
import com.abc.icbtc.web.dto.ApprovalDecisionResponse;
import com.abc.icbtc.web.dto.CreateDelegationRequest;
import com.abc.icbtc.web.dto.DelegationResponse;
import com.abc.icbtc.web.dto.EscalatedApprovalResponse;
import com.abc.icbtc.web.dto.PendingApprovalResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Approval workflow endpoints: the unified pending queue,
 * escalations, per-item decision history, and delegation management.
 *
 * <p>Creating and deactivating delegations is ADMINISTRATOR-only
 * (SecurityConfig). Listing delegations shows everything to an admin and
 * only the user's own delegations otherwise.
 */
@RestController
@RequestMapping("/api/v1/approvals")
public class ApprovalController {

    private final ApprovalService approvalService;
    private final DelegationService delegationService;
    private final AuditService auditService;

    public ApprovalController(ApprovalService approvalService, DelegationService delegationService,
                              AuditService auditService) {
        this.approvalService = approvalService;
        this.delegationService = delegationService;
        this.auditService = auditService;
    }

    /** All PENDING items across recommendations, mappings, plans and test cases. */
    @GetMapping("/pending")
    public ResponseEntity<List<PendingApprovalResponse>> pending() {
        return ResponseEntity.ok(approvalService.pendingQueue());
    }

    /** PENDING items older than the escalation threshold, oldest first. */
    @GetMapping("/escalated")
    public ResponseEntity<List<EscalatedApprovalResponse>> escalated() {
        return ResponseEntity.ok(approvalService.escalated());
    }

    /** Decision history for one item, oldest first. */
    @GetMapping("/{targetType}/{targetId}/decisions")
    public ResponseEntity<List<ApprovalDecisionResponse>> decisions(
            @PathVariable String targetType, @PathVariable Long targetId) {
        return ResponseEntity.ok(approvalService.decisionsFor(targetType, targetId));
    }

    @PostMapping("/delegations")
    public ResponseEntity<DelegationResponse> createDelegation(
            @Valid @RequestBody CreateDelegationRequest request) {
        ApprovalDelegation delegation = delegationService.create(
                request.delegator(), request.delegate(), request.targetType(), request.expiresAt());
        auditService.record(currentUsername(), "DELEGATION_CREATE",
                "Delegation " + delegation.getId() + ": " + delegation.getDelegator()
                        + " → " + delegation.getDelegate()
                        + (delegation.getTargetType() == null ? " (all types)"
                        : " (" + delegation.getTargetType() + ")"));
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(delegation));
    }

    @GetMapping("/delegations")
    public ResponseEntity<List<DelegationResponse>> listDelegations() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMINISTRATOR".equals(a.getAuthority()));
        List<DelegationResponse> response = delegationService
                .listFor(authentication.getName(), isAdmin).stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/delegations/{id}")
    public ResponseEntity<DelegationResponse> deactivateDelegation(@PathVariable Long id) {
        DelegationResponse response = toResponse(delegationService.deactivate(id));
        auditService.record(currentUsername(), "DELEGATION_DEACTIVATE",
                "Deactivated delegation " + id + " (" + response.delegator()
                        + " → " + response.delegate() + ")");
        return ResponseEntity.ok(response);
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    private DelegationResponse toResponse(ApprovalDelegation d) {
        return new DelegationResponse(d.getId(), d.getDelegator(), d.getDelegate(),
                d.getTargetType(), d.isActive(), d.getExpiresAt(), d.getCreatedAt());
    }
}
