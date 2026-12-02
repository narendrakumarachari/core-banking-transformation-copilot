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
 * One recorded run of the central orchestration layer.
 * The orchestrator never approves anything and never touches the
 * banking-domain tables — it only coordinates the existing agents and
 * records what it did, so every multi-agent answer is traceable back to
 * the agents that produced it and the request that triggered it.
 */
@Entity
@Table(name = "orchestration_runs")
public class OrchestrationRun {

    public enum OrchestrationStatus {
        COMPLETED, PARTIAL, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The raw user request, as received. */
    @Column(name = "request_text", nullable = false, columnDefinition = "TEXT")
    private String request;

    /** Deterministic intent label, e.g. "EXPLAIN_AND_MODERNISE". */
    @Column(nullable = false, length = 80)
    private String intent;

    /** Application the request was about, when one could be identified. */
    @Column(name = "application_name", length = 120)
    private String applicationName;

    /** Invoked agents as a JSON array of {agentType, targetName, status, summary}. */
    @Column(name = "agents_invoked_json", columnDefinition = "TEXT")
    private String agentsInvokedJson;

    /** Errors encountered as a JSON array of strings. */
    @Column(name = "errors_json", columnDefinition = "TEXT")
    private String errorsJson;

    /** Combined human-readable summary of all agent results. */
    @Column(name = "combined_summary", columnDefinition = "TEXT")
    private String combinedSummary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrchestrationStatus status = OrchestrationStatus.FAILED;

    /** Correlation id shared by the run, its agent runs and its events. */
    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "requested_by", nullable = false, length = 160)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    protected OrchestrationRun() {
        // JPA
    }

    public OrchestrationRun(String request, String intent, String applicationName,
                            String traceId, String requestedBy) {
        this.request = request;
        this.intent = intent;
        this.applicationName = applicationName;
        this.traceId = traceId;
        this.requestedBy = requestedBy;
    }

    public Long getId() {
        return id;
    }

    public String getRequest() {
        return request;
    }

    public String getIntent() {
        return intent;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getAgentsInvokedJson() {
        return agentsInvokedJson;
    }

    public void setAgentsInvokedJson(String agentsInvokedJson) {
        this.agentsInvokedJson = agentsInvokedJson;
    }

    public String getErrorsJson() {
        return errorsJson;
    }

    public void setErrorsJson(String errorsJson) {
        this.errorsJson = errorsJson;
    }

    public String getCombinedSummary() {
        return combinedSummary;
    }

    public void setCombinedSummary(String combinedSummary) {
        this.combinedSummary = combinedSummary;
    }

    public OrchestrationStatus getStatus() {
        return status;
    }

    public void setStatus(OrchestrationStatus status) {
        this.status = status;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
