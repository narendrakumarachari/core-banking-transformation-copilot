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
 * One per-risk record produced by the Risk Assessment Agent
 * / B8 / M13). Where {@link RiskAssessment} is the aggregate score
 * for an application, a RiskItem is one scored factor made actionable:
 * it carries its own severity, probability, business impact, evidence,
 * mitigation, owner and lifecycle status, and can be prioritised by
 * customer / financial / operational / regulatory impact.
 *
 * <p>Items are generated deterministically from the assessment factors
 * (see {@link com.abc.icbtc.service.agents.RiskAssessmentAgent}): one
 * item per factor. Severity is derived from the factor's points and the
 * application's risk level, and a score of 85 or above always escalates
 * the largest factor to CRITICAL. Items are read-only facts once created
 * except for their lifecycle status (OPEN → MITIGATING → RESOLVED),
 * which a human updates as the risk is worked.
 */
@Entity
@Table(name = "risk_items")
public class RiskItem {

    public enum RiskSeverity {
        CRITICAL, HIGH, MEDIUM, LOW
    }

    public enum RiskProbability {
        LOW, MEDIUM, HIGH
    }

    public enum RiskItemStatus {
        OPEN, MITIGATING, RESOLVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The aggregate assessment this item was generated from. */
    @Column(name = "assessment_id", nullable = false)
    private Long assessmentId;

    /** Human-readable risk id, unique per assessment: RSK-001, RSK-002, … */
    @Column(name = "risk_id", nullable = false, length = 20)
    private String riskId;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Category, e.g. dependency, data-quality, security, operational, regulatory, technology. */
    @Column(nullable = false, length = 30)
    private String category;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RiskSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RiskProbability probability;

    @Column(name = "business_impact", columnDefinition = "TEXT")
    private String businessImpact;

    @Column(columnDefinition = "TEXT")
    private String evidence;

    @Column(columnDefinition = "TEXT")
    private String mitigation;

    /** Owning role, e.g. SOLUTION_ARCHITECT, PROJECT_MANAGER, DATA_ENGINEER. */
    @Column(nullable = false, length = 40)
    private String owner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private RiskItemStatus status = RiskItemStatus.OPEN;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected RiskItem() {
        // JPA
    }

    public RiskItem(Long assessmentId, String riskId, String applicationName, String category,
                    String description, RiskSeverity severity, RiskProbability probability,
                    String businessImpact, String evidence, String mitigation, String owner) {
        this.assessmentId = assessmentId;
        this.riskId = riskId;
        this.applicationName = applicationName;
        this.category = category;
        this.description = description;
        this.severity = severity;
        this.probability = probability;
        this.businessImpact = businessImpact;
        this.evidence = evidence;
        this.mitigation = mitigation;
        this.owner = owner;
    }

    public Long getId() {
        return id;
    }

    public Long getAssessmentId() {
        return assessmentId;
    }

    public String getRiskId() {
        return riskId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public RiskSeverity getSeverity() {
        return severity;
    }

    public RiskProbability getProbability() {
        return probability;
    }

    public String getBusinessImpact() {
        return businessImpact;
    }

    public String getEvidence() {
        return evidence;
    }

    public String getMitigation() {
        return mitigation;
    }

    public String getOwner() {
        return owner;
    }

    public RiskItemStatus getStatus() {
        return status;
    }

    public void setStatus(RiskItemStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
