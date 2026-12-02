package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * An approval delegation: one user (the delegator) lends their
 * approval power to another user (the delegate) for a time. A delegated
 * approval counts as the DELEGATE's own decision — it is recorded with
 * decidedBy = delegate and a note "on behalf of &lt;delegator&gt;".
 *
 * <p>A delegation is usable only while {@code active} is true and
 * {@code expiresAt} is null or in the future. Only ADMINISTRATORs may
 * create or deactivate delegations. A delegation never changes the
 * role-based access rule on the approve endpoints themselves: the
 * delegate must still hold an approver role (ADMINISTRATOR,
 * SOLUTION_ARCHITECT or PROJECT_MANAGER) to call approve/reject.
 */
@Entity
@Table(name = "approval_delegations")
public class ApprovalDelegation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Username lending the approval power. */
    @Column(nullable = false, length = 160)
    private String delegator;

    /** Username receiving the approval power. */
    @Column(nullable = false, length = 160)
    private String delegate;

    /**
     * Item type the delegation covers (RECOMMENDATION, MIGRATION_MAPPING,
     * API_PLAN, TEST_CASE), or null for all types.
     */
    @Column(name = "target_type", length = 30)
    private String targetType;

    @Column(nullable = false)
    private boolean active = true;

    /** Optional expiry; null means no expiry (active until deactivated). */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ApprovalDelegation() {
        // JPA
    }

    public ApprovalDelegation(String delegator, String delegate, String targetType,
                              Instant expiresAt) {
        this.delegator = delegator;
        this.delegate = delegate;
        this.targetType = targetType;
        this.expiresAt = expiresAt;
    }

    /** True when this delegation may currently be used. */
    public boolean isUsable() {
        return active && (expiresAt == null || expiresAt.isAfter(Instant.now()));
    }

    public Long getId() {
        return id;
    }

    public String getDelegator() {
        return delegator;
    }

    public String getDelegate() {
        return delegate;
    }

    public String getTargetType() {
        return targetType;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
