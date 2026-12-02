package com.abc.icbtc.repository;

import com.abc.icbtc.domain.AgentRun;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentRunRepository extends JpaRepository<AgentRun, Long> {

    /** How many distinct applications have at least one run in the given status. */
    long countDistinctTargetNameByStatus(AgentRun.AgentRunStatus status);

    /** Most recent runs in the given status (caller pages, newest first). */
    List<AgentRun> findByStatusOrderByCompletedAtDesc(AgentRun.AgentRunStatus status, Pageable pageable);

    /** Latest run of one agent for one application in the given status. */
    Optional<AgentRun> findFirstByAgentTypeAndTargetNameAndStatusOrderByCompletedAtDesc(
            String agentType, String targetName, AgentRun.AgentRunStatus status);
}
