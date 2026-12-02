package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * One append-only audit record. Audit rows are written by
 * {@link com.abc.icbtc.service.AuditService} for logins, approvals and other
 * sensitive actions, and are never updated or deleted by the application.
 */
@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String username;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(length = 500)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    // Millisecond precision so the stored value (PostgreSQL keeps microseconds)
    // hashes the same after a round trip.
    private Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    /** Hash of the previous audit row ("GENESIS" for the first chained row). */
    @Column(name = "prev_hash", length = 64, updatable = false)
    private String prevHash;

    /** SHA-256 over prevHash + this row's content: edits or deletions break the chain. */
    @Column(name = "row_hash", length = 64, updatable = false)
    private String rowHash;

    protected AuditEvent() {
        // JPA
    }

    public AuditEvent(String username, String action, String details) {
        this.username = username;
        this.action = action;
        this.details = details;
    }

    /** Links this row into the tamper-evident chain (set once, before insert). */
    public void chain(String prevHash, String rowHash) {
        this.prevHash = prevHash;
        this.rowHash = rowHash;
    }

    public String getPrevHash() {
        return prevHash;
    }

    public String getRowHash() {
        return rowHash;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getAction() {
        return action;
    }

    public String getDetails() {
        return details;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
