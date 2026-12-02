package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ReadinessAssessment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReadinessAssessmentRepository extends JpaRepository<ReadinessAssessment, Long> {

    Page<ReadinessAssessment> findByApplicationName(String applicationName, Pageable pageable);
}
