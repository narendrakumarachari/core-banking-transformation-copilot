package com.abc.icbtc.repository;

import com.abc.icbtc.domain.KnowledgeFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeFeedbackRepository extends JpaRepository<KnowledgeFeedback, Long> {
}
