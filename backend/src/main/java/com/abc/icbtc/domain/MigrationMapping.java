package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One legacy-to-target field mapping proposed by the Data Migration Agent
 * UNVERIFIED until a human approves or
 * rejects it: a new mapping starts AI_SUGGESTED and may only be decided
 * (APPROVED or REJECTED) while it is AI_SUGGESTED or PENDING, through
 * {@link com.abc.icbtc.service.ApprovalService}.
 *
 * <h2>State machine</h2>
 * <pre>
 *   AI_SUGGESTED ──approve──▶ APPROVED
 *   AI_SUGGESTED ──reject───▶ REJECTED
 *   AI_SUGGESTED ──request-clarification──▶ NEEDS_CLARIFICATION
 *   PENDING ──approve──▶ APPROVED
 *   PENDING ──reject───▶ REJECTED
 *   PENDING ──request-clarification──▶ NEEDS_CLARIFICATION
 * </pre>
 * APPROVED and REJECTED are terminal. NEEDS_CLARIFICATION means a
 * reviewer asked the agent for clarification; the item leaves the
 * pending queue and is not decidable in that state — a fresh agent run
 * proposes a corrected mapping. PENDING is retained for mappings that
 * were explicitly moved into review (and for the pre-Tier-3 rows).
 * The {@code validationStatus} is separate from the approval state: it
 * records whether the mapping itself has been validated (UNVALIDATED
 * by default, VALID once a validation run confirms it, or
 * NEEDS_CLARIFICATION when validation raised a question).
 */
@Entity
@Table(name = "migration_mappings")
public class MigrationMapping {

    public enum MappingStatus {
        AI_SUGGESTED, PENDING, APPROVED, REJECTED, NEEDS_CLARIFICATION
    }

    /** Whether the mapping's types and transformation have been validated. */
    public enum ValidationStatus {
        UNVALIDATED, VALID, NEEDS_CLARIFICATION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Legacy source field, e.g. "CUST_ACCT". */
    @Column(name = "source_field", nullable = false, length = 60)
    private String sourceField;

    /** Target core-banking entity: Customer, Account, Transaction or Loan. */
    @Column(name = "target_entity", nullable = false, length = 30)
    private String targetEntity;

    /** Target field on that entity, e.g. "accountNumber". */
    @Column(name = "target_field", nullable = false, length = 60)
    private String targetField;

    /**
     * How the value is transformed: DIRECT_COPY, TYPE_CONVERSION or LOOKUP,
     * with a short human-readable note.
     */
    @Column(nullable = false, length = 500)
    private String transformation;

    /** Agent confidence in this mapping, 0.00–1.00. */
    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal confidence;

    /** Legacy source data type, e.g. "INTEGER (cents)". */
    @Column(name = "source_type", length = 60)
    private String sourceType;

    /** Target data type, e.g. "DECIMAL(19,2)". */
    @Column(name = "target_type", length = 60)
    private String targetType;

    /** The agent's explanation of why this mapping is correct. */
    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;

    /**
     * who produced the mapping - "RULE_ENGINE" (the deterministic
     * mapping tables) or "LLM" (mapping inference). The explanation text is
     * labelled accordingly; rule output is never called AI.
     */
    @Column(name = "generated_by", length = 20)
    private String generatedBy = "RULE_ENGINE";

    public String getGeneratedBy() {
        return generatedBy;
    }

    public void setGeneratedBy(String generatedBy) {
        this.generatedBy = generatedBy;
    }

    /** Validation state of the mapping itself. */
    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false, length = 20)
    private ValidationStatus validationStatus = ValidationStatus.UNVALIDATED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MappingStatus status = MappingStatus.AI_SUGGESTED;

    @Column(name = "reviewed_by", length = 160)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected MigrationMapping() {
        // JPA
    }

    public MigrationMapping(String applicationName, String sourceField, String targetEntity,
                            String targetField, String transformation, BigDecimal confidence) {
        this.applicationName = applicationName;
        this.sourceField = sourceField;
        this.targetEntity = targetEntity;
        this.targetField = targetField;
        this.transformation = transformation;
        this.confidence = confidence;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getSourceField() {
        return sourceField;
    }

    public String getTargetEntity() {
        return targetEntity;
    }

    public String getTargetField() {
        return targetField;
    }

    public String getTransformation() {
        return transformation;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public String getAiExplanation() {
        return aiExplanation;
    }

    public void setAiExplanation(String aiExplanation) {
        this.aiExplanation = aiExplanation;
    }

    public ValidationStatus getValidationStatus() {
        return validationStatus;
    }

    public void setValidationStatus(ValidationStatus validationStatus) {
        this.validationStatus = validationStatus;
    }

    public MappingStatus getStatus() {
        return status;
    }

    public void setStatus(MappingStatus status) {
        this.status = status;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public void setReviewedBy(String reviewedBy) {
        this.reviewedBy = reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public String getReviewReason() {
        return reviewReason;
    }

    public void setReviewReason(String reviewReason) {
        this.reviewReason = reviewReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
