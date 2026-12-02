package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One readiness assessment produced by the Readiness Agent.
 * Read-only like {@link RiskAssessment}: a fresh run supersedes older
 * rows and history is kept for the audit trail.
 */
@Entity
@Table(name = "readiness_assessments")
public class ReadinessAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Readiness score, 0–100. */
    @Column(nullable = false)
    private int score;

    /** The five weighted dimensions as a JSON document. */
    @Column(name = "dimensions_json", columnDefinition = "TEXT")
    private String dimensionsJson;

    @Column(name = "assessed_by", nullable = false, length = 160)
    private String assessedBy;

    @Column(name = "assessed_at", nullable = false)
    private Instant assessedAt = Instant.now();

    protected ReadinessAssessment() {
        // JPA
    }

    public ReadinessAssessment(String applicationName, int score, String dimensionsJson,
                               String assessedBy) {
        this.applicationName = applicationName;
        this.score = score;
        this.dimensionsJson = dimensionsJson;
        this.assessedBy = assessedBy;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public int getScore() {
        return score;
    }

    public String getDimensionsJson() {
        return dimensionsJson;
    }

    public String getAssessedBy() {
        return assessedBy;
    }

    public Instant getAssessedAt() {
        return assessedAt;
    }
}
