package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One human decision on one human-gated item. This is the
 * audit-grade decision log: every approve/reject on a recommendation,
 * migration mapping, API plan or test case is recorded here, in addition
 * to the item's own reviewedBy/reviewedAt fields.
 *
 * <p>A HIGH-risk application needs two DISTINCT approvers before an item
 * is APPROVED (see {@link com.abc.icbtc.service.ApprovalPolicy}); any
 * single REJECTED decision rejects the item immediately. A user cannot
 * approve the same item twice. The item's status therefore only flips to
 * APPROVED once the required number of distinct approvals is recorded.
 */
@Entity
@Table(name = "approval_decisions")
public class ApprovalDecision {

    public enum Decision {
        APPROVED, REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Item type: RECOMMENDATION, MIGRATION_MAPPING, API_PLAN or TEST_CASE.
     */
    @Column(name = "target_type", nullable = false, length = 30)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    /** Username of the human who decided. */
    @Column(name = "decided_by", nullable = false, length = 160)
    private String decidedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Decision decision;

    /**
     * Rejection reason, or a delegation note such as
     * "[on behalf of architect@abcbank.demo]" when the decision was made
     * under a delegation. Null for a plain approval.
     */
    @Column(length = 500)
    private String reason;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt = Instant.now();

    protected ApprovalDecision() {
        // JPA
    }

    public ApprovalDecision(String targetType, Long targetId, String decidedBy,
                            Decision decision, String reason) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.decidedBy = decidedBy;
        this.decision = decision;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public Decision getDecision() {
        return decision;
    }

    public String getReason() {
        return reason;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
