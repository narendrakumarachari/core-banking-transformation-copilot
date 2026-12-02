package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One risk assessment produced by the Risk Assessment Agent.
 * Assessments are read-only facts — there is no approve/reject, because
 * human approval applies to the actions a risk recommends (via
 * recommendations), not to the measured score itself. A fresh run for the
 * same application supersedes older rows; history is kept for the audit
 * trail.
 */
@Entity
@Table(name = "risk_assessments")
public class RiskAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Risk score, 0–100. */
    @Column(nullable = false)
    private int score;

    /** LOW (<40), MEDIUM (40–69) or HIGH (>=70). */
    @Column(nullable = false, length = 10)
    private String level;

    /** The scored factors as a JSON array of {"factor", "points"}. */
    @Column(name = "factors_json", columnDefinition = "TEXT")
    private String factorsJson;

    /** Suggested mitigations as a JSON array of strings. */
    @Column(name = "mitigations_json", columnDefinition = "TEXT")
    private String mitigationsJson;

    @Column(name = "assessed_by", nullable = false, length = 160)
    private String assessedBy;

    @Column(name = "assessed_at", nullable = false)
    private Instant assessedAt = Instant.now();

    protected RiskAssessment() {
        // JPA
    }

    public RiskAssessment(String applicationName, int score, String level,
                          String factorsJson, String mitigationsJson, String assessedBy) {
        this.applicationName = applicationName;
        this.score = score;
        this.level = level;
        this.factorsJson = factorsJson;
        this.mitigationsJson = mitigationsJson;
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

    public String getLevel() {
        return level;
    }

    public String getFactorsJson() {
        return factorsJson;
    }

    public String getMitigationsJson() {
        return mitigationsJson;
    }

    public String getAssessedBy() {
        return assessedBy;
    }

    public Instant getAssessedAt() {
        return assessedAt;
    }
}
