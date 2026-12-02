package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Single-row table holding the hash of the newest audit row. Writers lock this
 * row (SELECT... FOR UPDATE) so concurrent audit inserts are chained in order.
 */
@Entity
@Table(name = "audit_chain_head")
public class AuditChainHead {

    public static final short ID = 1;
    public static final String GENESIS = "GENESIS";

    @Id
    private Short id = ID;

    @Column(name = "last_hash", nullable = false, length = 64)
    private String lastHash = GENESIS;

    @Column(name = "last_event_id")
    private Long lastEventId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public AuditChainHead() {
        // JPA + first use
    }

    public void advance(String hash, Long eventId) {
        this.lastHash = hash;
        this.lastEventId = eventId;
        this.updatedAt = Instant.now();
    }

    public String getLastHash() {
        return lastHash;
    }

    public Long getLastEventId() {
        return lastEventId;
    }
}
