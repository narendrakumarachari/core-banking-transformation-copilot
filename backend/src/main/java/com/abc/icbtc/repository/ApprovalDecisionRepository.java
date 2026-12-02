package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ApprovalDecision;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, Long> {

    List<ApprovalDecision> findByTargetTypeAndTargetIdOrderByDecidedAtAsc(
            String targetType, Long targetId);

    boolean existsByTargetTypeAndTargetIdAndDecidedByAndDecision(
            String targetType, Long targetId, String decidedBy, ApprovalDecision.Decision decision);
}
