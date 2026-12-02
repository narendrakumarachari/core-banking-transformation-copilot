package com.abc.icbtc.service;

import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.web.dto.MigrationMappingResponse;
import java.time.Instant;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Migration-mapping lifecycle. A mapping starts PENDING and is decided
 * through {@link ApprovalService}: HIGH-risk applications need
 * two distinct approvers, any single rejection rejects immediately, and a
 * user cannot approve the same item twice. Every decision is persisted in
 * the decision log and audited.
 */
@Service
public class MigrationMappingService {

    private final MigrationMappingRepository mappings;
    private final ApprovalService approvalService;

    public MigrationMappingService(MigrationMappingRepository mappings,
                                   ApprovalService approvalService) {
        this.mappings = mappings;
        this.approvalService = approvalService;
    }

    public Page<MigrationMappingResponse> list(Pageable pageable, String status, String applicationName) {
        MigrationMapping.MappingStatus parsed = parseStatus(status);
        Page<MigrationMapping> page;
        if (parsed != null && applicationName != null && !applicationName.isBlank()) {
            page = mappings.findByStatusAndApplicationName(parsed, applicationName.trim(), pageable);
        } else if (parsed != null) {
            page = mappings.findByStatus(parsed, pageable);
        } else if (applicationName != null && !applicationName.isBlank()) {
            page = mappings.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = mappings.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public MigrationMappingResponse get(Long id) {
        return toResponse(findById(id));
    }

    public MigrationMapping findById(Long id) {
        return mappings.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Migration mapping not found: " + id));
    }

    @Transactional
    public MigrationMappingResponse approve(Long id, String username) {
        return decide(id, username, "approved", null);
    }

    @Transactional
    public MigrationMappingResponse reject(Long id, String username, String reason) {
        return decide(id, username, "rejected", reason);
    }

    /**
     * Requests clarification on a mapping. Allowed only
     * while the mapping is AI_SUGGESTED or PENDING; moves it to
     * NEEDS_CLARIFICATION, which removes it from the pending queue until
     * a fresh agent run proposes a corrected mapping. The reason is
     * recorded as the review reason and audited.
     */
    @Transactional
    public MigrationMappingResponse requestClarification(Long id, String username, String reason) {
        MigrationMapping mapping = findById(id);
        if (mapping.getStatus() != MigrationMapping.MappingStatus.AI_SUGGESTED
                && mapping.getStatus() != MigrationMapping.MappingStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Migration mapping " + id + " is " + mapping.getStatus()
                            + " and cannot be sent for clarification");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A clarification reason is required");
        }
        mapping.setStatus(MigrationMapping.MappingStatus.NEEDS_CLARIFICATION);
        mapping.setReviewedBy(username);
        mapping.setReviewedAt(Instant.now());
        mapping.setReviewReason(reason.trim());
        return toResponse(mappings.save(mapping));
    }

    private MigrationMappingResponse decide(Long id, String username, String decision, String reason) {
        MigrationMapping mapping = findById(id);
        if (mapping.getStatus() != MigrationMapping.MappingStatus.PENDING
                && mapping.getStatus() != MigrationMapping.MappingStatus.AI_SUGGESTED) {
            throw new IllegalArgumentException(
                    "Migration mapping " + id + " is not pending (status: "
                            + mapping.getStatus() + ") and cannot be decided again");
        }
        ApprovalService.DecisionOutcome outcome = approvalService.decide(
                "MIGRATION_MAPPING", id, mapping.getApplicationName(), username, decision, reason);
        if ("APPROVED".equals(outcome.finalStatus())) {
            mapping.setStatus(MigrationMapping.MappingStatus.APPROVED);
        } else if ("REJECTED".equals(outcome.finalStatus())) {
            mapping.setStatus(MigrationMapping.MappingStatus.REJECTED);
        }
        if (!"PENDING".equals(outcome.finalStatus())) {
            mapping.setReviewedBy(username);
            mapping.setReviewedAt(Instant.now());
            mapping.setReviewReason(outcome.effectiveReason());
        }
        MigrationMapping saved = mappings.save(mapping);
        return toResponse(saved);
    }

    private MigrationMapping.MappingStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return MigrationMapping.MappingStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown migration mapping status: " + status);
        }
    }

    public MigrationMappingResponse toResponse(MigrationMapping m) {
        ApprovalService.ApprovalCounts counts = approvalService.counts(
                "MIGRATION_MAPPING", m.getId(), m.getApplicationName());
        return new MigrationMappingResponse(m.getId(), m.getApplicationName(), m.getSourceField(),
                m.getTargetEntity(), m.getTargetField(), m.getTransformation(), m.getConfidence(),
                m.getSourceType(), m.getTargetType(), m.getAiExplanation(),
                m.getValidationStatus().name(),
                m.getStatus().name(), m.getReviewedBy(), m.getReviewedAt(), m.getReviewReason(),
                m.getCreatedAt(), counts.approvalsReceived(), counts.approvalsRequired());
    }
}
