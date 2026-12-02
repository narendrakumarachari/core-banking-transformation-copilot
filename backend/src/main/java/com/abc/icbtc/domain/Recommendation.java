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
 * A modernization recommendation produced by an AI agent for one
 * application. The recommendation is UNVERIFIED until a human approves or
 * rejects it: status starts PENDING and may only move once, to APPROVED
 * or REJECTED. Every decision is audited and records who decided and why.
 */
@Entity
@Table(name = "recommendations")
public class Recommendation {

    public enum RecommendationStatus {
        PENDING, APPROVED, REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Agent that produced the recommendation, e.g. "modernization-recommendation". */
    @Column(name = "agent_type", nullable = false, length = 60)
    private String agentType;

    /** Recommended strategy: RETAIN, REFACTOR, RE_ARCHITECT, REPLACE, REPLATFORM, REHOST, RETIRE. */
    @Column(nullable = false, length = 30)
    private String strategy;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String rationale;

    /** Evidence as a JSON document: the analysis findings relied on. */
    @Column(name = "evidence_json", columnDefinition = "TEXT")
    private String evidenceJson;

    /** benefits of the recommended strategy, as a JSON array of strings. */
    @Column(name = "benefits_json", columnDefinition = "TEXT")
    private String benefitsJson;

    /** risks of the recommended strategy, as a JSON array of strings. */
    @Column(name = "risks_json", columnDefinition = "TEXT")
    private String risksJson;

    /** dependencies of the recommended strategy, as a JSON array of strings. */
    @Column(name = "dependencies_json", columnDefinition = "TEXT")
    private String dependenciesJson;

    /**
     * Disclaimer carried on every recommendation: estimates are
     * produced by the rule-based estimation heuristic and are not validated project commitments.
     */
    public static final String ESTIMATE_DISCLAIMER =
            "Rule-based estimate (heuristic model v1) — not a validated project commitment.";

    /** Effort estimate: S, M or L. */
    @Column(nullable = false, length = 5)
    private String effort;

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal confidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecommendationStatus status = RecommendationStatus.PENDING;

    @Column(name = "reviewed_by", length = 160)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Recommendation() {
        // JPA
    }

    public Recommendation(String applicationName, String agentType, String strategy,
                          String rationale, String evidenceJson, String effort,
                          BigDecimal confidence) {
        this.applicationName = applicationName;
        this.agentType = agentType;
        this.strategy = strategy;
        this.rationale = rationale;
        this.evidenceJson = evidenceJson;
        this.effort = effort;
        this.confidence = confidence;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getAgentType() {
        return agentType;
    }

    public String getStrategy() {
        return strategy;
    }

    public String getRationale() {
        return rationale;
    }

    public String getEvidenceJson() {
        return evidenceJson;
    }

    public String getBenefitsJson() {
        return benefitsJson;
    }

    public void setBenefitsJson(String benefitsJson) {
        this.benefitsJson = benefitsJson;
    }

    public String getRisksJson() {
        return risksJson;
    }

    public void setRisksJson(String risksJson) {
        this.risksJson = risksJson;
    }

    public String getDependenciesJson() {
        return dependenciesJson;
    }

    public void setDependenciesJson(String dependenciesJson) {
        this.dependenciesJson = dependenciesJson;
    }

    public String getEffort() {
        return effort;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public RecommendationStatus getStatus() {
        return status;
    }

    public void setStatus(RecommendationStatus status) {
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
