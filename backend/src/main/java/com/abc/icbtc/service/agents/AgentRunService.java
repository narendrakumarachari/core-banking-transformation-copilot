package com.abc.icbtc.service.agents;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.repository.AgentRunRepository;
import com.abc.icbtc.service.AuditService;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and completes persisted {@link AgentRun} records. Every
 * completed run is audited so agent executions are
 * traceable in the audit history alongside approvals and logins.
 */
@Service
public class AgentRunService {

    private final AgentRunRepository runs;
    private final AuditService auditService;

    public AgentRunService(AgentRunRepository runs, AuditService auditService) {
        this.runs = runs;
        this.auditService = auditService;
    }

    @Transactional
    public AgentRun start(String agentType, String targetType, Long targetId,
                          String targetName, String requestedBy) {
        AgentRun run = new AgentRun(agentType, targetType, targetId, targetName, requestedBy);
        run.setStatus(AgentRun.AgentRunStatus.RUNNING);
        run.setVersionLabel(agentType + "-rules@v1");
        return runs.save(run);
    }

    @Transactional
    public AgentRun complete(AgentRun run, String summary, String findingsJson) {
        run.setStatus(AgentRun.AgentRunStatus.COMPLETED);
        run.setSummary(summary);
        run.setFindingsJson(findingsJson);
        run.setCompletedAt(Instant.now());
        AgentRun saved = runs.save(run);
        auditService.record(run.getRequestedBy(), "AGENT_RUN",
                "Agent " + run.getAgentType() + " completed for "
                        + (run.getTargetName() == null ? run.getTargetType() : run.getTargetName())
                        + ": " + summary);
        return saved;
    }

    @Transactional
    public AgentRun fail(AgentRun run, String summary) {
        run.setStatus(AgentRun.AgentRunStatus.FAILED);
        run.setSummary(summary);
        run.setCompletedAt(Instant.now());
        return runs.save(run);
    }
}
