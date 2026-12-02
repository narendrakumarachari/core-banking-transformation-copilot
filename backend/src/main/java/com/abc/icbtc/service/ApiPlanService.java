package com.abc.icbtc.service;

import com.abc.icbtc.domain.ApiPlan;
import com.abc.icbtc.repository.ApiPlanRepository;
import com.abc.icbtc.web.dto.ApiPlanResponse;
import java.time.Instant;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API-plan lifecycle. A plan starts PENDING and is decided through
 * {@link ApprovalService}: HIGH-risk applications need two
 * distinct approvers, any single rejection rejects immediately, and a user
 * cannot approve the same item twice. Every decision is persisted in the
 * decision log and audited.
 */
@Service
public class ApiPlanService {

    private final ApiPlanRepository plans;
    private final ApprovalService approvalService;

    public ApiPlanService(ApiPlanRepository plans, ApprovalService approvalService) {
        this.plans = plans;
        this.approvalService = approvalService;
    }

    public Page<ApiPlanResponse> list(Pageable pageable, String status, String applicationName) {
        ApiPlan.ApiPlanStatus parsed = parseStatus(status);
        Page<ApiPlan> page;
        if (parsed != null && applicationName != null && !applicationName.isBlank()) {
            page = plans.findByStatusAndApplicationName(parsed, applicationName.trim(), pageable);
        } else if (parsed != null) {
            page = plans.findByStatus(parsed, pageable);
        } else if (applicationName != null && !applicationName.isBlank()) {
            page = plans.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = plans.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public ApiPlanResponse get(Long id) {
        return toResponse(findById(id));
    }

    public ApiPlan findById(Long id) {
        return plans.findById(id)
                .orElseThrow(() -> new NoSuchElementException("API plan not found: " + id));
    }

    @Transactional
    public ApiPlanResponse approve(Long id, String username) {
        return decide(id, username, "approved", null);
    }

    @Transactional
    public ApiPlanResponse reject(Long id, String username, String reason) {
        return decide(id, username, "rejected", reason);
    }

    private ApiPlanResponse decide(Long id, String username, String decision, String reason) {
        ApiPlan plan = findById(id);
        if (plan.getStatus() != ApiPlan.ApiPlanStatus.PENDING) {
            throw new IllegalArgumentException(
                    "API plan " + id + " is not pending (status: "
                            + plan.getStatus() + ") and cannot be decided again");
        }
        ApprovalService.DecisionOutcome outcome = approvalService.decide(
                "API_PLAN", id, plan.getApplicationName(), username, decision, reason);
        if ("APPROVED".equals(outcome.finalStatus())) {
            plan.setStatus(ApiPlan.ApiPlanStatus.APPROVED);
        } else if ("REJECTED".equals(outcome.finalStatus())) {
            plan.setStatus(ApiPlan.ApiPlanStatus.REJECTED);
        }
        if (!"PENDING".equals(outcome.finalStatus())) {
            plan.setReviewedBy(username);
            plan.setReviewedAt(Instant.now());
            plan.setReviewReason(outcome.effectiveReason());
        }
        ApiPlan saved = plans.save(plan);
        return toResponse(saved);
    }

    private ApiPlan.ApiPlanStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ApiPlan.ApiPlanStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown API plan status: " + status);
        }
    }

    public ApiPlanResponse toResponse(ApiPlan p) {
        ApprovalService.ApprovalCounts counts = approvalService.counts(
                "API_PLAN", p.getId(), p.getApplicationName());
        return new ApiPlanResponse(p.getId(), p.getApplicationName(), p.getLegacyInterface(),
                p.getHttpMethod(), p.getRestPath(), p.getDescription(),
                p.getOpenApiSpec(), p.getControllerTemplate(), p.getDtoTemplate(),
                p.getServiceInterfaceTemplate(), p.getBackwardCompatNotes(),
                p.getVersioningNotes(),
                p.getStatus().name(), p.getReviewedBy(), p.getReviewedAt(), p.getReviewReason(),
                p.getCreatedAt(), counts.approvalsReceived(), counts.approvalsRequired());
    }
}
