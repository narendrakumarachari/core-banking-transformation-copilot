package com.abc.icbtc.service;

import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.web.dto.TestCaseResponse;
import java.time.Instant;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Test-case lifecycle. A case starts PENDING and is decided through
 * {@link ApprovalService}: HIGH-risk applications need two
 * distinct approvers, any single rejection rejects immediately, and a user
 * cannot approve the same item twice. Every decision is persisted in the
 * decision log and audited.
 */
@Service
public class TestCaseService {

    private final TestCaseRepository testCases;
    private final ApprovalService approvalService;

    public TestCaseService(TestCaseRepository testCases, ApprovalService approvalService) {
        this.testCases = testCases;
        this.approvalService = approvalService;
    }

    public Page<TestCaseResponse> list(Pageable pageable, String status, String applicationName) {
        TestCase.TestCaseStatus parsed = parseStatus(status);
        Page<TestCase> page;
        if (parsed != null && applicationName != null && !applicationName.isBlank()) {
            page = testCases.findByStatusAndApplicationName(parsed, applicationName.trim(), pageable);
        } else if (parsed != null) {
            page = testCases.findByStatus(parsed, pageable);
        } else if (applicationName != null && !applicationName.isBlank()) {
            page = testCases.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = testCases.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public TestCaseResponse get(Long id) {
        return toResponse(findById(id));
    }

    public TestCase findById(Long id) {
        return testCases.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Test case not found: " + id));
    }

    @Transactional
    public TestCaseResponse approve(Long id, String username) {
        return decide(id, username, "approved", null);
    }

    @Transactional
    public TestCaseResponse reject(Long id, String username, String reason) {
        return decide(id, username, "rejected", reason);
    }

    private TestCaseResponse decide(Long id, String username, String decision, String reason) {
        TestCase testCase = findById(id);
        if (testCase.getStatus() != TestCase.TestCaseStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Test case " + id + " is not pending (status: "
                            + testCase.getStatus() + ") and cannot be decided again");
        }
        ApprovalService.DecisionOutcome outcome = approvalService.decide(
                "TEST_CASE", id, testCase.getApplicationName(), username, decision, reason);
        if ("APPROVED".equals(outcome.finalStatus())) {
            testCase.setStatus(TestCase.TestCaseStatus.APPROVED);
        } else if ("REJECTED".equals(outcome.finalStatus())) {
            testCase.setStatus(TestCase.TestCaseStatus.REJECTED);
        }
        if (!"PENDING".equals(outcome.finalStatus())) {
            testCase.setReviewedBy(username);
            testCase.setReviewedAt(Instant.now());
            testCase.setReviewReason(outcome.effectiveReason());
        }
        TestCase saved = testCases.save(testCase);
        return toResponse(saved);
    }

    private TestCase.TestCaseStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return TestCase.TestCaseStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown test case status: " + status);
        }
    }

    public TestCaseResponse toResponse(TestCase t) {
        ApprovalService.ApprovalCounts counts = approvalService.counts(
                "TEST_CASE", t.getId(), t.getApplicationName());
        return new TestCaseResponse(t.getId(), t.getApplicationName(), t.getName(),
                t.getCategory().name(), t.getSteps(), t.getExpectedResult(),
                t.getJunitTemplate(), t.getApiAutomationTemplate(), t.getSqlValidationQuery(),
                t.getRequirementRef(), t.getCoverageNote(),
                t.getStatus().name(), t.getReviewedBy(), t.getReviewedAt(), t.getReviewReason(),
                t.getCreatedAt(), counts.approvalsReceived(), counts.approvalsRequired());
    }
}
