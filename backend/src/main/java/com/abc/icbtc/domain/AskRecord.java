package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One recorded Knowledge Assistant question/answer pair (B2/M3 feedback,
 * Every ask is persisted so feedback can be attached
 * to it later via {@link KnowledgeFeedback}; the record also gives the
 * audit trail for which answers were given, by whom and with what
 * confidence. Answers remain demo answers — unverified until a human
 * checks them against the cited sources.
 */
@Entity
@Table(name = "ask_records")
public class AskRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Column(nullable = false)
    private double confidence;

    @Column(nullable = false, length = 60)
    private String provider;

    @Column(nullable = false, length = 60)
    private String model;

    /** JSON array of citation objects, as returned to the caller. */
    @Column(name = "citations_json", columnDefinition = "TEXT")
    private String citationsJson;

    @Column(name = "asked_by", nullable = false, length = 160)
    private String askedBy;

    @Column(name = "asked_at", nullable = false, updatable = false)
    private Instant askedAt = Instant.now();

    protected AskRecord() {
        // JPA
    }

    public AskRecord(String question, String answer, double confidence, String provider,
                     String model, String citationsJson, String askedBy) {
        this.question = question;
        this.answer = answer;
        this.confidence = confidence;
        this.provider = provider;
        this.model = model;
        this.citationsJson = citationsJson;
        this.askedBy = askedBy;
    }

    public Long getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public double getConfidence() {
        return confidence;
    }

    public String getProvider() {
        return provider;
    }

    public String getModel() {
        return model;
    }

    public String getCitationsJson() {
        return citationsJson;
    }

    public String getAskedBy() {
        return askedBy;
    }

    public Instant getAskedAt() {
        return askedAt;
    }
}
