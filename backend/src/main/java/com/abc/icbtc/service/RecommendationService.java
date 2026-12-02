package com.abc.icbtc.service;

import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.service.agents.ModernizationRecommendationAgent;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.abc.icbtc.web.dto.RecommendationResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recommendation lifecycle. A recommendation starts PENDING and is decided
 * through {@link ApprovalService}: HIGH-risk applications need
 * two distinct approvers, any single rejection rejects immediately, and a
 * user cannot approve the same item twice. Every decision is persisted in
 * the decision log and audited.
 */
@Service
public class RecommendationService {

    private final RecommendationRepository recommendations;
    private final ModernizationRecommendationAgent recommendationAgent;
    private final ApprovalService approvalService;
    private final ObjectMapper objectMapper;

    public RecommendationService(RecommendationRepository recommendations,
                                 ModernizationRecommendationAgent recommendationAgent,
                                 ApprovalService approvalService,
                                 ObjectMapper objectMapper) {
        this.recommendations = recommendations;
        this.recommendationAgent = recommendationAgent;
        this.approvalService = approvalService;
        this.objectMapper = objectMapper;
    }

    public Page<RecommendationResponse> list(Pageable pageable, String status) {
        Page<Recommendation> page;
        if (status == null || status.isBlank()) {
            page = recommendations.findAll(pageable);
        } else {
            Recommendation.RecommendationStatus parsed;
            try {
                parsed = Recommendation.RecommendationStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unknown recommendation status: " + status);
            }
            page = recommendations.findByStatus(parsed, pageable);
        }
        return page.map(this::toResponse);
    }

    public RecommendationResponse get(Long id) {
        return toResponse(findById(id));
    }

    public Recommendation findById(Long id) {
        return recommendations.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Recommendation not found: " + id));
    }

    @Transactional
    public RecommendationResponse runFor(String applicationName) {
        ApplicationSummary app = recommendationAgent.resolve(applicationName);
        return toResponse(recommendationAgent.recommend(app));
    }

    @Transactional
    public RecommendationResponse approve(Long id, String username) {
        return decide(id, username, "approved", null);
    }

    @Transactional
    public RecommendationResponse reject(Long id, String username, String reason) {
        return decide(id, username, "rejected", reason);
    }

    private RecommendationResponse decide(Long id, String username, String decision, String reason) {
        Recommendation recommendation = findById(id);
        if (recommendation.getStatus() != Recommendation.RecommendationStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Recommendation " + id + " is not pending (status: "
                            + recommendation.getStatus() + ") and cannot be decided again");
        }
        ApprovalService.DecisionOutcome outcome = approvalService.decide(
                "RECOMMENDATION", id, recommendation.getApplicationName(), username, decision, reason);
        if ("APPROVED".equals(outcome.finalStatus())) {
            recommendation.setStatus(Recommendation.RecommendationStatus.APPROVED);
        } else if ("REJECTED".equals(outcome.finalStatus())) {
            recommendation.setStatus(Recommendation.RecommendationStatus.REJECTED);
        }
        if (!"PENDING".equals(outcome.finalStatus())) {
            recommendation.setReviewedBy(username);
            recommendation.setReviewedAt(Instant.now());
            recommendation.setReviewReason(outcome.effectiveReason());
        }
        Recommendation saved = recommendations.save(recommendation);
        return toResponse(saved);
    }

    public RecommendationResponse toResponse(Recommendation r) {
        JsonNode evidence = parseJson(r.getEvidenceJson());
        ApprovalService.ApprovalCounts counts = approvalService.counts(
                "RECOMMENDATION", r.getId(), r.getApplicationName());
        return new RecommendationResponse(r.getId(), r.getApplicationName(), r.getAgentType(),
                r.getStrategy(), r.getRationale(), evidence, r.getEffort(),
                r.getConfidence(), parseStringList(r.getBenefitsJson()),
                parseStringList(r.getRisksJson()), parseStringList(r.getDependenciesJson()),
                Recommendation.ESTIMATE_DISCLAIMER,
                r.getStatus().name(), r.getReviewedBy(),
                r.getReviewedAt(), r.getReviewReason(), r.getCreatedAt(),
                counts.approvalsReceived(), counts.approvalsRequired());
    }

    private java.util.List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return java.util.List.of();
        }
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(
                            java.util.List.class, String.class));
        } catch (Exception ex) {
            return java.util.List.of();
        }
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.nullNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.nullNode();
        }
    }
}
