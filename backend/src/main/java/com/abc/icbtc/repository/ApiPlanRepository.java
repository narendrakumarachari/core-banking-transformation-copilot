package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ApiPlan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiPlanRepository extends JpaRepository<ApiPlan, Long> {

    Page<ApiPlan> findByStatus(ApiPlan.ApiPlanStatus status, Pageable pageable);

    Page<ApiPlan> findByApplicationName(String applicationName, Pageable pageable);

    Page<ApiPlan> findByStatusAndApplicationName(
            ApiPlan.ApiPlanStatus status, String applicationName, Pageable pageable);
}
