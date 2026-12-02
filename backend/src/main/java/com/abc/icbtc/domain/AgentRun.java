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
 * One recorded execution of an AI agent. Every agent run is
 * persisted with its findings so that AI output is traceable and a human
 * can review exactly what the agent saw and concluded before acting on it.
 * Agent output is unverified until a human approves the resulting
 * recommendation — see {@link Recommendation}.
 */
@Entity
@Table(name = "agent_runs")
public class AgentRun {

    public enum AgentRunStatus {
        PENDING, RUNNING, COMPLETED, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Agent identifier, e.g. "legacy-code-analysis". */
    @Column(name = "agent_type", nullable = false, length = 60)
    private String agentType;

    /** What the run targeted, e.g. "APPLICATION". */
    @Column(name = "target_type", nullable = false, length = 40)
    private String targetType;

    /** Inventory id of the target, when known. */
    @Column(name = "target_id")
    private Long targetId;

    /** Human-readable target name, e.g. "Payment Engine". */
    @Column(name = "target_name", nullable = false, length = 120)
    private String targetName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AgentRunStatus status = AgentRunStatus.PENDING;

    @Column(length = 500)
    private String summary;

    /** Findings as a JSON document (see the agent that produced them). */
    @Column(name = "findings_json", columnDefinition = "TEXT")
    private String findingsJson;

    /** "LLM" or "RULE_ENGINE". */
    @jakarta.persistence.Column(name = "generated_by", length = 20)
    private String generatedBy = "RULE_ENGINE";

    /** rule-set version, or model + prompt version for LLM output. */
    @jakarta.persistence.Column(name = "version_label", length = 160)
    private String versionLabel;

    public String getGeneratedBy() {
        return generatedBy;
    }

    public void setGeneratedBy(String generatedBy) {
        this.generatedBy = generatedBy;
    }

    public String getVersionLabel() {
        return versionLabel;
    }

    public void setVersionLabel(String versionLabel) {
        this.versionLabel = versionLabel;
    }

    @Column(name = "requested_by", nullable = false, length = 160)
    private String requestedBy;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AgentRun() {
        // JPA
    }

    public AgentRun(String agentType, String targetType, Long targetId,
                    String targetName, String requestedBy) {
        this.agentType = agentType;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetName = targetName;
        this.requestedBy = requestedBy;
    }

    public Long getId() {
        return id;
    }

    public String getAgentType() {
        return agentType;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getTargetName() {
        return targetName;
    }

    public AgentRunStatus getStatus() {
        return status;
    }

    public void setStatus(AgentRunStatus status) {
        this.status = status;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getFindingsJson() {
        return findingsJson;
    }

    public void setFindingsJson(String findingsJson) {
        this.findingsJson = findingsJson;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
