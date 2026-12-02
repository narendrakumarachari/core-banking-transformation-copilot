package com.abc.icbtc.repository;

import com.abc.icbtc.domain.RiskItem;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiskItemRepository extends JpaRepository<RiskItem, Long> {

    Page<RiskItem> findByApplicationName(String applicationName, Pageable pageable);

    List<RiskItem> findByApplicationName(String applicationName);

    List<RiskItem> findByAssessmentId(Long assessmentId);

    long countByApplicationNameAndStatus(String applicationName, RiskItem.RiskItemStatus status);
}
