package com.abc.icbtc.repository;

import com.abc.icbtc.domain.Recommendation;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {

    Page<Recommendation> findByStatus(Recommendation.RecommendationStatus status, Pageable pageable);

    Page<Recommendation> findByApplicationName(String applicationName, Pageable pageable);

    /** Latest recommendation for an application. */
    Optional<Recommendation> findFirstByApplicationNameOrderByCreatedAtDesc(String applicationName);

    long countByApplicationName(String applicationName);

    long countByApplicationNameAndStatus(
            String applicationName, Recommendation.RecommendationStatus status);
}
