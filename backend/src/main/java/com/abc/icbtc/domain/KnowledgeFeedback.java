package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** One piece of feedback on a Knowledge Assistant answer (B2/M3). */
@Entity
@Table(name = "knowledge_feedback")
public class KnowledgeFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ask_record_id", nullable = false)
    private AskRecord askRecord;

    @Column(nullable = false)
    private boolean helpful;

    @Column(length = 1000)
    private String comment;

    @Column(name = "given_by", nullable = false, length = 160)
    private String givenBy;

    @Column(name = "given_at", nullable = false, updatable = false)
    private Instant givenAt = Instant.now();

    protected KnowledgeFeedback() {
        // JPA
    }

    public KnowledgeFeedback(AskRecord askRecord, boolean helpful, String comment, String givenBy) {
        this.askRecord = askRecord;
        this.helpful = helpful;
        this.comment = comment;
        this.givenBy = givenBy;
    }

    public Long getId() {
        return id;
    }

    public AskRecord getAskRecord() {
        return askRecord;
    }

    public boolean isHelpful() {
        return helpful;
    }

    public String getComment() {
        return comment;
    }

    public String getGivenBy() {
        return givenBy;
    }

    public Instant getGivenAt() {
        return givenAt;
    }
}
