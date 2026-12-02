package com.abc.icbtc.repository;

import com.abc.icbtc.domain.RequirementAnalysis;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequirementAnalysisRepository extends JpaRepository<RequirementAnalysis, Long> {

    List<RequirementAnalysis> findByStatus(RequirementAnalysis.Status status);

    List<RequirementAnalysis> findTop50ByOrderByCreatedAtDesc();
}
