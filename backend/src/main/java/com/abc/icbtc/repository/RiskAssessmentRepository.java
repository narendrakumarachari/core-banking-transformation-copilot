package com.abc.icbtc.repository;

import com.abc.icbtc.domain.RiskAssessment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, Long> {

    Page<RiskAssessment> findByApplicationName(String applicationName, Pageable pageable);
}
