package com.abc.icbtc.web;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.service.agents.ApiModernizationAgent;
import com.abc.icbtc.service.agents.BusinessAnalysisAgent;
import com.abc.icbtc.service.agents.DataMigrationAgent;
import com.abc.icbtc.service.agents.ReadinessAgent;
import com.abc.icbtc.service.agents.RiskAssessmentAgent;
import com.abc.icbtc.service.agents.TestingAgent;
import com.abc.icbtc.web.dto.AgentRunResponse;
import com.abc.icbtc.web.dto.RunAgentRequest;
import com.abc.icbtc.web.dto.RunBusinessAnalysisRequest;
import com.abc.icbtc.web.dto.RunReadinessRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * agent execution endpoints, plus the Business Analysis
 * Agent run endpoint. The run history (GET /api/v1/agents/runs) lives in
 * {@link AgentController} and covers these agents too.
 */
@RestController
@RequestMapping("/api/v1/agents")
public class SpecialistAgentsController {

    private final DataMigrationAgent dataMigrationAgent;
    private final ApiModernizationAgent apiModernizationAgent;
    private final TestingAgent testingAgent;
    private final RiskAssessmentAgent riskAssessmentAgent;
    private final ReadinessAgent readinessAgent;
    private final BusinessAnalysisAgent businessAnalysisAgent;
    private final ObjectMapper objectMapper;

    public SpecialistAgentsController(DataMigrationAgent dataMigrationAgent,
                                  ApiModernizationAgent apiModernizationAgent,
                                  TestingAgent testingAgent,
                                  RiskAssessmentAgent riskAssessmentAgent,
                                  ReadinessAgent readinessAgent,
                                  BusinessAnalysisAgent businessAnalysisAgent,
                                  ObjectMapper objectMapper) {
        this.dataMigrationAgent = dataMigrationAgent;
        this.apiModernizationAgent = apiModernizationAgent;
        this.testingAgent = testingAgent;
        this.riskAssessmentAgent = riskAssessmentAgent;
        this.readinessAgent = readinessAgent;
        this.businessAnalysisAgent = businessAnalysisAgent;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/data-migration/run")
    public ResponseEntity<AgentRunResponse> runDataMigration(
            @Valid @RequestBody RunAgentRequest request) {
        AgentRun run = dataMigrationAgent.execute(request.applicationName(), currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    @PostMapping("/api-modernization/run")
    public ResponseEntity<AgentRunResponse> runApiModernization(
            @Valid @RequestBody RunAgentRequest request) {
        AgentRun run = apiModernizationAgent.execute(request.applicationName(), currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    @PostMapping("/testing/run")
    public ResponseEntity<AgentRunResponse> runTesting(
            @Valid @RequestBody RunAgentRequest request) {
        AgentRun run = testingAgent.execute(request.applicationName(), currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    @PostMapping("/risk/run")
    public ResponseEntity<AgentRunResponse> runRisk(
            @Valid @RequestBody RunAgentRequest request) {
        AgentRun run = riskAssessmentAgent.execute(request.applicationName(), currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    /**
     * Runs the Business Analysis Agent for one application and
     * topic. The analysis is informational — there is no approve/reject.
     */
    @PostMapping("/business-analysis/run")
    public ResponseEntity<AgentRunResponse> runBusinessAnalysis(
            @Valid @RequestBody RunBusinessAnalysisRequest request) {
        AgentRun run = businessAnalysisAgent.execute(request.applicationName(), request.topic(),
                currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    /**
     * Runs the Readiness Agent. The application name is optional: an
     * absent or blank name assesses ALL applications in the inventory.
     * An empty body is accepted as well.
     */
    @PostMapping("/readiness/run")
    public ResponseEntity<AgentRunResponse> runReadiness(
            @Valid @RequestBody(required = false) RunReadinessRequest request) {
        String applicationName = request == null ? null : request.applicationName();
        AgentRun run = readinessAgent.execute(applicationName, currentUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    private AgentRunResponse toResponse(AgentRun run) {
        JsonNode findings = null;
        if (run.getFindingsJson() != null) {
            try {
                findings = objectMapper.readTree(run.getFindingsJson());
            } catch (Exception ex) {
                findings = objectMapper.nullNode();
            }
        }
        return new AgentRunResponse(run.getId(), run.getAgentType(), run.getTargetType(),
                run.getTargetId(), run.getTargetName(), run.getStatus().name(),
                run.getSummary(), findings,
                run.getRequestedBy(), run.getStartedAt(), run.getCompletedAt());
    }
}
