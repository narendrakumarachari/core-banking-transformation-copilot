package com.abc.icbtc.repository;

import com.abc.icbtc.domain.TestCase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestCaseRepository extends JpaRepository<TestCase, Long> {

    Page<TestCase> findByStatus(TestCase.TestCaseStatus status, Pageable pageable);

    Page<TestCase> findByApplicationName(String applicationName, Pageable pageable);

    Page<TestCase> findByStatusAndApplicationName(
            TestCase.TestCaseStatus status, String applicationName, Pageable pageable);

    long countByApplicationName(String applicationName);

    long countByApplicationNameAndStatus(
            String applicationName, TestCase.TestCaseStatus status);

    /** per-category counts for the readiness checklist. */
    long countByApplicationNameAndCategory(String applicationName, TestCase.TestCategory category);

    long countByApplicationNameAndCategoryAndStatus(
            String applicationName, TestCase.TestCategory category, TestCase.TestCaseStatus status);
}
