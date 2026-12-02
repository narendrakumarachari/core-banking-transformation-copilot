package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One demo-validation run: the generated
 * test cases for one application, executed against the live banking domain
 * inside a single transaction that is rolled back, so the run exercises
 * real code with real database writes without mutating demo data.
 * The per-case outcomes live in {@link ValidationResult}.
 */
@Entity
@Table(name = "validation_runs")
public class ValidationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(name = "run_at", nullable = false, updatable = false)
    private Instant runAt = Instant.now();

    @Column(name = "run_by", length = 160)
    private String runBy;

    @Column(name = "passed_count", nullable = false)
    private int passedCount;

    @Column(name = "failed_count", nullable = false)
    private int failedCount;

    @Column(name = "total_count", nullable = false)
    private int totalCount;

    protected ValidationRun() {
        // JPA
    }

    public ValidationRun(String applicationName, String runBy,
                         int passedCount, int failedCount, int totalCount) {
        this.applicationName = applicationName;
        this.runBy = runBy;
        this.passedCount = passedCount;
        this.failedCount = failedCount;
        this.totalCount = totalCount;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public Instant getRunAt() {
        return runAt;
    }

    public String getRunBy() {
        return runBy;
    }

    public int getPassedCount() {
        return passedCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public int getTotalCount() {
        return totalCount;
    }
}
