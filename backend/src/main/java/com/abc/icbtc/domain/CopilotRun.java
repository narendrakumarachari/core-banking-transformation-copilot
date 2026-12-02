package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One run of the flagship copilot flow (gaps C1, C3): requirement in ->
 * evidence-backed findings from each step -> human approval gate -> audit.
 * Every intermediate step result is stored in {@code stepsJson}.
 */
@Entity
@Table(name = "copilot_runs")
public class CopilotRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requirement_analysis_id")
    private Long requirementAnalysisId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "steps_json", columnDefinition = "TEXT")
    private String stepsJson;

    @Column(name = "ai_steps")
    private int aiSteps;

    @Column(name = "rule_steps")
    private int ruleSteps;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "requested_by", nullable = false, length = 160)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "duration_ms")
    private long durationMs;

    protected CopilotRun() {
    }

    public CopilotRun(String title, String traceId, String requestedBy) {
        this.title = title;
        this.traceId = traceId;
        this.requestedBy = requestedBy;
    }

    public Long getId() { return id; }
    public Long getRequirementAnalysisId() { return requirementAnalysisId; }
    public void setRequirementAnalysisId(Long id) { this.requirementAnalysisId = id; }
    public String getTitle() { return title; }
    public String getStepsJson() { return stepsJson; }
    public void setStepsJson(String stepsJson) { this.stepsJson = stepsJson; }
    public int getAiSteps() { return aiSteps; }
    public void setAiSteps(int aiSteps) { this.aiSteps = aiSteps; }
    public int getRuleSteps() { return ruleSteps; }
    public void setRuleSteps(int ruleSteps) { this.ruleSteps = ruleSteps; }
    public String getTraceId() { return traceId; }
    public String getRequestedBy() { return requestedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
}
