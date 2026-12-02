package com.abc.icbtc.web;

import com.abc.icbtc.domain.AgentRun;
import com.abc.icbtc.repository.AgentRunRepository;
import com.abc.icbtc.service.RecommendationService;
import com.abc.icbtc.service.agents.LegacyCodeAnalysisAgent;
import com.abc.icbtc.service.agents.ModernizationRecommendationAgent;
import com.abc.icbtc.web.dto.AgentRunResponse;
import com.abc.icbtc.web.dto.RecommendationResponse;
import com.abc.icbtc.web.dto.RunAgentRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Agent execution endpoints: run the agents and inspect their runs. */
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final LegacyCodeAnalysisAgent analysisAgent;
    private final ModernizationRecommendationAgent recommendationAgent;
    private final RecommendationService recommendationService;
    private final AgentRunRepository runs;
    private final ObjectMapper objectMapper;

    public AgentController(LegacyCodeAnalysisAgent analysisAgent,
                           ModernizationRecommendationAgent recommendationAgent,
                           RecommendationService recommendationService,
                           AgentRunRepository runs,
                           ObjectMapper objectMapper) {
        this.analysisAgent = analysisAgent;
        this.recommendationAgent = recommendationAgent;
        this.recommendationService = recommendationService;
        this.runs = runs;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/legacy-analysis/run")
    public ResponseEntity<AgentRunResponse> runAnalysis(
            @Valid @RequestBody RunAgentRequest request) {
        String username = currentUsername();
        AgentRun run;
        if (request.sourceCode() != null && !request.sourceCode().isBlank()) {
            // ad-hoc analysis of the supplied code.
            run = analysisAgent.executeAdHoc(request.applicationName(), request.sourceCode(),
                    request.fileName(), username);
        } else {
            run = analysisAgent.execute(request.applicationName(), username);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(run));
    }

    @PostMapping("/recommendations/run")
    public ResponseEntity<RecommendationResponse> runRecommendation(
            @Valid @RequestBody RunAgentRequest request) {
        String username = currentUsername();
        AgentRun run = recommendationAgent.execute(request.applicationName(), username);
        Long recommendationId = run.getFindingsJson() == null ? null
                : parseFindings(run.getFindingsJson()).path("recommendationId").asLong(-1);
        RecommendationResponse response = recommendationId != null && recommendationId > 0
                ? recommendationService.get(recommendationId)
                : null;
        if (response == null) {
            throw new IllegalStateException("Recommendation agent run did not produce a recommendation");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/runs")
    public ResponseEntity<Page<AgentRunResponse>> listRuns(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(runs.findAll(pageable).map(this::toResponse));
    }

    @GetMapping("/runs/{id}")
    public ResponseEntity<AgentRunResponse> getRun(@PathVariable Long id) {
        AgentRun run = runs.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Agent run not found: " + id));
        return ResponseEntity.ok(toResponse(run));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    private JsonNode parseFindings(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.nullNode();
        }
    }

    private AgentRunResponse toResponse(AgentRun run) {
        return new AgentRunResponse(run.getId(), run.getAgentType(), run.getTargetType(),
                run.getTargetId(), run.getTargetName(), run.getStatus().name(),
                run.getSummary(), parseFindings(run.getFindingsJson()),
                run.getRequestedBy(), run.getStartedAt(), run.getCompletedAt());
    }
}
