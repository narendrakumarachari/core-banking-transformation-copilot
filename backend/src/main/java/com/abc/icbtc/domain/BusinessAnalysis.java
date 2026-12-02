package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One business analysis produced by the Business Analysis Agent
 * the ninth agent.
 *
 * <p>An analysis explains one application's business workflow for one
 * topic, derived only from the seeded ABC Bank knowledge documents. Every
 * extracted statement is labelled DOCUMENTED and carries a citation to the
 * chunk and document it came from; statements the documents do not cover
 * are recorded as gaps labelled ASSUMED — the agent never invents a fact
 * to fill a gap. Analyses are informational, like legacy code analyses:
 * there is no approve/reject, because human approval applies to the
 * actions an analysis recommends, not to the explanation itself. A fresh
 * run for the same application and topic supersedes older rows; history
 * is kept for the audit trail.
 */
@Entity
@Table(name = "business_analyses")
public class BusinessAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(nullable = false, length = 500)
    private String topic;

    @Column(length = 1000)
    private String summary;

    /** Workflow steps as a JSON array of {text, label, chunkId, documentId, documentTitle}. */
    @Column(name = "workflow_steps_json", columnDefinition = "TEXT")
    private String workflowStepsJson;

    /** Lifecycle states as a JSON array of {text, label, chunkId, documentId, documentTitle}. */
    @Column(name = "lifecycle_states_json", columnDefinition = "TEXT")
    private String lifecycleStatesJson;

    /** Business rules as a JSON array of {text, label, chunkId, documentId, documentTitle}. */
    @Column(name = "business_rules_json", columnDefinition = "TEXT")
    private String businessRulesJson;

    /** Coverage gaps as a JSON array of {text, label} — always labelled ASSUMED. */
    @Column(name = "gaps_json", columnDefinition = "TEXT")
    private String gapsJson;

    /** Confidence 0.0–1.0; 0.0 means no document covered the topic. */
    @Column(nullable = false)
    private double confidence;

    @Column(name = "analysed_by", nullable = false, length = 160)
    private String analysedBy;

    @Column(name = "analysed_at", nullable = false)
    private Instant analysedAt = Instant.now();

    protected BusinessAnalysis() {
        // JPA
    }

    public BusinessAnalysis(String applicationName, String topic, String summary,
                            String workflowStepsJson, String lifecycleStatesJson,
                            String businessRulesJson, String gapsJson,
                            double confidence, String analysedBy) {
        this.applicationName = applicationName;
        this.topic = topic;
        this.summary = summary;
        this.workflowStepsJson = workflowStepsJson;
        this.lifecycleStatesJson = lifecycleStatesJson;
        this.businessRulesJson = businessRulesJson;
        this.gapsJson = gapsJson;
        this.confidence = confidence;
        this.analysedBy = analysedBy;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getTopic() {
        return topic;
    }

    public String getSummary() {
        return summary;
    }

    public String getWorkflowStepsJson() {
        return workflowStepsJson;
    }

    public String getLifecycleStatesJson() {
        return lifecycleStatesJson;
    }

    public String getBusinessRulesJson() {
        return businessRulesJson;
    }

    public String getGapsJson() {
        return gapsJson;
    }

    public double getConfidence() {
        return confidence;
    }

    public String getAnalysedBy() {
        return analysedBy;
    }

    public Instant getAnalysedAt() {
        return analysedAt;
    }
}
