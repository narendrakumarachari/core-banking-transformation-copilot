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
 * One REST endpoint design proposed by the API Modernization Agent
 * for a legacy interface (SOAP operation, batch file or screen).
 * UNVERIFIED until a human approves or rejects it: status starts PENDING
 * and may only move once, to APPROVED or REJECTED.
 */
@Entity
@Table(name = "api_plans")
public class ApiPlan {

    public enum ApiPlanStatus {
        PENDING, APPROVED, REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** The legacy interface being replaced, e.g. "SOAP SubmitPayment (PAY-001)". */
    @Column(name = "legacy_interface", nullable = false, length = 200)
    private String legacyInterface;

    /** HTTP method: GET, POST, PUT or DELETE. */
    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod;

    /** REST path, e.g. "/api/v1/accounts/{id}/transactions". */
    @Column(name = "rest_path", nullable = false, length = 200)
    private String restPath;

    /** Request/response fields and the auth note (JWT required). */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    /**
     * generated API design artefacts, all nullable and
     * clearly labelled as generated templates inside their text.
     * OpenAPI YAML fragment for the planned endpoint.
     */
    @Column(name = "openapi_spec", columnDefinition = "TEXT")
    private String openApiSpec;

    /** Spring Boot controller skeleton for the planned endpoint. */
    @Column(name = "controller_template", columnDefinition = "TEXT")
    private String controllerTemplate;

    /** DTO (request/response record) skeleton. */
    @Column(name = "dto_template", columnDefinition = "TEXT")
    private String dtoTemplate;

    /** Service interface skeleton behind the controller. */
    @Column(name = "service_interface_template", columnDefinition = "TEXT")
    private String serviceInterfaceTemplate;

    /** Backward-compatibility analysis for the legacy interface. */
    @Column(name = "backward_compat_notes", columnDefinition = "TEXT")
    private String backwardCompatNotes;

    /** Versioning analysis (URL versioning, deprecation policy). */
    @Column(name = "versioning_notes", columnDefinition = "TEXT")
    private String versioningNotes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApiPlanStatus status = ApiPlanStatus.PENDING;

    @Column(name = "reviewed_by", length = 160)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ApiPlan() {
        // JPA
    }

    public ApiPlan(String applicationName, String legacyInterface, String httpMethod,
                   String restPath, String description) {
        this.applicationName = applicationName;
        this.legacyInterface = legacyInterface;
        this.httpMethod = httpMethod;
        this.restPath = restPath;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getLegacyInterface() {
        return legacyInterface;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public String getRestPath() {
        return restPath;
    }

    public String getDescription() {
        return description;
    }

    public String getOpenApiSpec() {
        return openApiSpec;
    }

    public void setOpenApiSpec(String openApiSpec) {
        this.openApiSpec = openApiSpec;
    }

    public String getControllerTemplate() {
        return controllerTemplate;
    }

    public void setControllerTemplate(String controllerTemplate) {
        this.controllerTemplate = controllerTemplate;
    }

    public String getDtoTemplate() {
        return dtoTemplate;
    }

    public void setDtoTemplate(String dtoTemplate) {
        this.dtoTemplate = dtoTemplate;
    }

    public String getServiceInterfaceTemplate() {
        return serviceInterfaceTemplate;
    }

    public void setServiceInterfaceTemplate(String serviceInterfaceTemplate) {
        this.serviceInterfaceTemplate = serviceInterfaceTemplate;
    }

    public String getBackwardCompatNotes() {
        return backwardCompatNotes;
    }

    public void setBackwardCompatNotes(String backwardCompatNotes) {
        this.backwardCompatNotes = backwardCompatNotes;
    }

    public String getVersioningNotes() {
        return versioningNotes;
    }

    public void setVersioningNotes(String versioningNotes) {
        this.versioningNotes = versioningNotes;
    }

    public ApiPlanStatus getStatus() {
        return status;
    }

    public void setStatus(ApiPlanStatus status) {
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
