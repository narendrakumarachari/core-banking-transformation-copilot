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
 * A business requirement and its impact analysis (gap B: requirements
 * analysis and impact assessment). The analysis result is stored as JSON
 * together with its provenance (LLM with model + prompt version, or the rule
 * engine with its rule-set version). The analysis is human-gated: it
 * goes through the approval workflow as target type REQUIREMENT_ANALYSIS.
 */
@Entity
@Table(name = "requirement_analyses")
public class RequirementAnalysis {

    public enum Status {
        PENDING, APPROVED, REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "requirement_text", nullable = false, columnDefinition = "TEXT")
    private String requirementText;

    /** Primary affected application (drives the approval policy). */
    @Column(name = "application_name", length = 120)
    private String applicationName;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "generated_by", nullable = false, length = 20)
    private String generatedBy;

    @Column(name = "model", length = 120)
    private String model;

    @Column(name = "prompt_version", length = 120)
    private String promptVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "created_by", nullable = false, length = 160)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected RequirementAnalysis() {
    }

    public RequirementAnalysis(String title, String requirementText, String createdBy) {
        this.title = title;
        this.requirementText = requirementText;
        this.createdBy = createdBy;
        this.generatedBy = "RULE_ENGINE";
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getRequirementText() { return requirementText; }
    public String getApplicationName() { return applicationName; }
    public void setApplicationName(String applicationName) { this.applicationName = applicationName; }
    public String getResultJson() { return resultJson; }
    public void setResultJson(String resultJson) { this.resultJson = resultJson; }
    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
