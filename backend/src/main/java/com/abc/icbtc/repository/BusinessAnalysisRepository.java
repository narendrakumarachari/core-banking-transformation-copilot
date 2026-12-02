package com.abc.icbtc.repository;

import com.abc.icbtc.domain.BusinessAnalysis;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessAnalysisRepository extends JpaRepository<BusinessAnalysis, Long> {

    Page<BusinessAnalysis> findByApplicationName(String applicationName, Pageable pageable);
}
