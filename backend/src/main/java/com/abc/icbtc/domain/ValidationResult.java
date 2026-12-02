package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One executed test case inside a {@link ValidationRun}. */
@Entity
@Table(name = "validation_results")
public class ValidationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "validation_run_id", nullable = false)
    private ValidationRun validationRun;

    @Column(name = "test_case_id")
    private Long testCaseId;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 20)
    private String category;

    @Column(nullable = false)
    private boolean passed;

    @Column(name = "expected_result", columnDefinition = "TEXT")
    private String expectedResult;

    @Column(name = "actual_result", columnDefinition = "TEXT")
    private String actualResult;

    @Column(columnDefinition = "TEXT")
    private String detail;

    protected ValidationResult() {
        // JPA
    }

    public ValidationResult(ValidationRun validationRun, Long testCaseId, String name,
                            String category, boolean passed, String expectedResult,
                            String actualResult, String detail) {
        this.validationRun = validationRun;
        this.testCaseId = testCaseId;
        this.name = name;
        this.category = category;
        this.passed = passed;
        this.expectedResult = expectedResult;
        this.actualResult = actualResult;
        this.detail = detail;
    }

    public Long getId() {
        return id;
    }

    public ValidationRun getValidationRun() {
        return validationRun;
    }

    public Long getTestCaseId() {
        return testCaseId;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public boolean isPassed() {
        return passed;
    }

    public String getExpectedResult() {
        return expectedResult;
    }

    public String getActualResult() {
        return actualResult;
    }

    public String getDetail() {
        return detail;
    }
}
