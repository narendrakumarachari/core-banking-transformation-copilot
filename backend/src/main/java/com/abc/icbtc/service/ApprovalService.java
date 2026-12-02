package com.abc.icbtc.service;

import com.abc.icbtc.domain.ApiPlan;
import com.abc.icbtc.domain.ApprovalDecision;
import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.Recommendation;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.repository.ApiPlanRepository;
import com.abc.icbtc.repository.ApprovalDecisionRepository;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.RecommendationRepository;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.service.events.EventPublisher;
import com.abc.icbtc.web.dto.ApprovalDecisionResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.abc.icbtc.web.dto.EscalatedApprovalResponse;
import com.abc.icbtc.web.dto.PendingApprovalResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single approval implementation for all four human-gated item types:
 * recommendations, migration mappings, API plans and test
 * cases. The four item services delegate their approve/reject to this
 * service — there is exactly one place where the rules live.
 *
 * <h2>Rules</h2>
 * <ul>
 *   <li>An item may only be decided while it is PENDING — or, for
 *       migration mappings, AI_SUGGESTED (new mappings
 *       start AI_SUGGESTED and are decidable in that state). A decision
 *       on an already-decided item is rejected with 400. Mappings in
 *       NEEDS_CLARIFICATION are not decidable and leave the pending
 *       queue until a fresh agent run proposes a corrected mapping.
 *   <li>Approval needs {@link ApprovalPolicy#requiredApprovals}: 2 distinct
 *       approvers for HIGH-risk applications, 1 otherwise. The item stays
 *       PENDING until the required number of DISTINCT approvals is
 *       recorded; a second approval by the same user is rejected with 400.
 *   <li>Any single REJECTED decision rejects the item immediately.
 *   <li>Every decision is persisted as an {@link ApprovalDecision} and
 *       audited via {@link AuditService#recordApproval}.
 *   <li>A decision made under an active delegation is recorded with
 *       decidedBy = the delegate and a note "on behalf of &lt;delegator&gt;".
 * </ul>
 */
@Service
public class ApprovalService {

    /** The four human-gated item types. */
    public static final List<String> TARGET_TYPES = List.of(
            "RECOMMENDATION", "MIGRATION_MAPPING", "API_PLAN", "TEST_CASE", "REQUIREMENT_ANALYSIS");

    /** Outcome of recording one decision. */
    public record DecisionOutcome(
            /** PENDING (more approvals needed), APPROVED or REJECTED. */
            String finalStatus,
            int approvalsReceived,
            int approvalsRequired,
            /** Distinct users who have approved so far. */
            List<String> decidedBy,
            /** The reason stored on the decision (with any delegation note). */
            String effectiveReason,
            /** Delegator username when the decision was made under a delegation. */
            String delegatedFrom) {
    }

    /** Current approval progress for one item. */
    public record ApprovalCounts(int approvalsReceived, int approvalsRequired, List<String> decidedBy) {
    }

    private final ApprovalDecisionRepository decisions;
    private final ApprovalPolicy policy;
    private final DelegationService delegationService;
    private final AuditService auditService;
    private final RecommendationRepository recommendations;
    private final MigrationMappingRepository mappings;
    private final ApiPlanRepository plans;
    private final TestCaseRepository testCases;

    /** Days a pending item may wait before it shows up as escalated. */
    private final int escalationDays;

    /** Event publisher for APPROVAL_DECIDED (mock unless Kafka is enabled). */
    private final EventPublisher eventPublisher;

    private final ObjectMapper objectMapper;

    public ApprovalService(ApprovalDecisionRepository decisions,
                           ApprovalPolicy policy,
                           DelegationService delegationService,
                           AuditService auditService,
                           RecommendationRepository recommendations,
                           MigrationMappingRepository mappings,
                           ApiPlanRepository plans,
                           TestCaseRepository testCases,
                           @Value("${icbtc.approvals.escalation-days:7}") int escalationDays,
                           EventPublisher eventPublisher,
                           ObjectMapper objectMapper) {
        this.decisions = decisions;
        this.policy = policy;
        this.delegationService = delegationService;
        this.auditService = auditService;
        this.recommendations = recommendations;
        this.mappings = mappings;
        this.plans = plans;
        this.testCases = testCases;
        this.escalationDays = escalationDays;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    /**
     * Records one decision. {@code decision} is "approved" or "rejected"
     * (lowercase, as the item services pass it). A rejection requires a
     * non-blank reason.
     */
    @Transactional
    public DecisionOutcome decide(String targetType, Long targetId, String applicationName,
                                  String username, String decision, String reason) {
        String type = requireKnownTargetType(targetType);
        if (!"approved".equals(decision) && !"rejected".equals(decision)) {
            throw new IllegalArgumentException("Unknown decision: " + decision);
        }
        if ("rejected".equals(decision) && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A rejection reason is required");
        }

        List<ApprovalDecision> existing = decisions
                .findByTargetTypeAndTargetIdOrderByDecidedAtAsc(type, targetId);
        if (existing.stream().anyMatch(d -> d.getDecision() == ApprovalDecision.Decision.REJECTED)) {
            throw new IllegalArgumentException(
                    type + " " + targetId + " was already rejected and cannot be decided again");
        }
        List<String> approvers = approvedBy(existing);
        int required = policy.requiredApprovals(applicationName);
        if (approvers.size() >= required) {
            throw new IllegalArgumentException(
                    type + " " + targetId + " was already approved and cannot be decided again");
        }
        if ("approved".equals(decision) && approvers.contains(username)) {
            throw new IllegalArgumentException(
                    username + " has already approved " + type + " " + targetId);
        }

        String delegatedFrom = delegationService.activeDelegationFor(username, type)
                .map(d -> d.getDelegator())
                .orElse(null);
        String effectiveReason = reason == null ? null : reason.trim();
        if (delegatedFrom != null) {
            String note = "[on behalf of " + delegatedFrom + "]";
            effectiveReason = effectiveReason == null || effectiveReason.isBlank()
                    ? note : effectiveReason + " " + note;
        }

        ApprovalDecision.Decision stored = "approved".equals(decision)
                ? ApprovalDecision.Decision.APPROVED : ApprovalDecision.Decision.REJECTED;
        decisions.save(new ApprovalDecision(type, targetId, username, stored, effectiveReason));
        auditService.recordApproval(username, type, String.valueOf(targetId), decision);

        List<String> after = approvedBy(
                decisions.findByTargetTypeAndTargetIdOrderByDecidedAtAsc(type, targetId));
        String finalStatus = "rejected".equals(decision) ? "REJECTED"
                : after.size() >= required ? "APPROVED" : "PENDING";
        publishApprovalDecided(type, targetId, username, decision, finalStatus);
        return new DecisionOutcome(finalStatus, after.size(), required, after,
                effectiveReason, delegatedFrom);
    }

    /**
     * Publishes APPROVAL_DECIDED. Publishing never changes
     * the decision outcome or the response shape — a publisher failure
     * is swallowed by the publisher itself.
     */
    private void publishApprovalDecided(String targetType, Long targetId, String username,
                                        String decision, String finalStatus) {
        try {
            String payload = objectMapper.writeValueAsString(java.util.Map.of(
                    "targetType", targetType,
                    "targetId", targetId,
                    "decision", decision,
                    "finalStatus", finalStatus,
                    "decidedBy", username));
            eventPublisher.publish(EventPublisher.APPROVAL_DECIDED, payload);
        } catch (Exception ex) {
            // Event publishing must never fail an approval decision.
            org.slf4j.LoggerFactory.getLogger(ApprovalService.class)
                    .warn("Could not publish APPROVAL_DECIDED for {} {}: {}",
                            targetType, targetId, ex.getMessage());
        }
    }

    /** Approval progress for one item (0 approvals when none recorded yet). */
    @Transactional(readOnly = true)
    public ApprovalCounts counts(String targetType, Long targetId, String applicationName) {
        String type = requireKnownTargetType(targetType);
        List<String> approvers = approvedBy(
                decisions.findByTargetTypeAndTargetIdOrderByDecidedAtAsc(type, targetId));
        return new ApprovalCounts(approvers.size(), policy.requiredApprovals(applicationName), approvers);
    }

    /** Decision history for one item, oldest first. */
    @Transactional(readOnly = true)
    public List<ApprovalDecisionResponse> decisionsFor(String targetType, Long targetId) {
        String type = requireKnownTargetType(targetType);
        return decisions.findByTargetTypeAndTargetIdOrderByDecidedAtAsc(type, targetId).stream()
                .map(d -> new ApprovalDecisionResponse(d.getId(), d.getTargetType(), d.getTargetId(),
                        d.getDecidedBy(), d.getDecision().name(), d.getReason(), d.getDecidedAt()))
                .toList();
    }

    /** All PENDING items across the four types, oldest first. */
    @Transactional(readOnly = true)
    public List<PendingApprovalResponse> pendingQueue() {
        return pendingItems().stream()
                .sorted(Comparator.comparing(PendingApprovalResponse::createdAt))
                .toList();
    }

    /**
     * PENDING items older than the escalation threshold
     * ({@code icbtc.approvals.escalation-days}, default 7), oldest first.
     * Computed on read — there is no scheduled job.
     */
    @Transactional(readOnly = true)
    public List<EscalatedApprovalResponse> escalated() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(escalationDays));
        return pendingItems().stream()
                .filter(p -> p.createdAt().isBefore(cutoff))
                .sorted(Comparator.comparing(PendingApprovalResponse::createdAt))
                .map(p -> new EscalatedApprovalResponse(p.targetType(), p.targetId(),
                        p.applicationName(), p.title(), p.status(), p.createdAt(),
                        Duration.between(p.createdAt(), Instant.now()).toDays(),
                        true, p.approvalsReceived(), p.approvalsRequired(), p.decidedBy()))
                .toList();
    }

    private List<PendingApprovalResponse> pendingItems() {
        List<PendingApprovalResponse> items = new ArrayList<>();
        recommendations.findByStatus(Recommendation.RecommendationStatus.PENDING, Pageable.unpaged())
                .forEach(r -> items.add(pending("RECOMMENDATION", r.getId(), r.getApplicationName(),
                        "Recommend " + r.getStrategy() + " for " + r.getApplicationName(),
                        r.getCreatedAt())));
        mappings.findByStatusIn(List.of(MigrationMapping.MappingStatus.PENDING,
                        MigrationMapping.MappingStatus.AI_SUGGESTED))
                .forEach(m -> items.add(pending("MIGRATION_MAPPING", m.getId(), m.getApplicationName(),
                        m.getSourceField() + " → " + m.getTargetEntity() + "." + m.getTargetField(),
                        m.getCreatedAt())));
        plans.findByStatus(ApiPlan.ApiPlanStatus.PENDING, Pageable.unpaged())
                .forEach(p -> items.add(pending("API_PLAN", p.getId(), p.getApplicationName(),
                        p.getHttpMethod() + " " + p.getRestPath(), p.getCreatedAt())));
        testCases.findByStatus(TestCase.TestCaseStatus.PENDING, Pageable.unpaged())
                .forEach(t -> items.add(pending("TEST_CASE", t.getId(), t.getApplicationName(),
                        t.getName(), t.getCreatedAt())));
        for (PendingApprovalSource source : extraSources) {
            source.pending().forEach(p -> items.add(pending(p.targetType(), p.targetId(), p.applicationName(),
                    p.title(), p.createdAt())));
        }
        return items;
    }

    /** Additional human-gated item types (e.g. REQUIREMENT_ANALYSIS) contribute to the queue here. */
    public interface PendingApprovalSource {
        record Item(String targetType, Long targetId, String applicationName, String title, Instant createdAt) {
        }

        List<Item> pending();
    }

    private List<PendingApprovalSource> extraSources = List.of();

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setExtraSources(List<PendingApprovalSource> extraSources) {
        this.extraSources = extraSources == null ? List.of() : extraSources;
    }

    private PendingApprovalResponse pending(String targetType, Long targetId, String applicationName,
                                            String title, Instant createdAt) {
        ApprovalCounts counts = counts(targetType, targetId, applicationName);
        return new PendingApprovalResponse(targetType, targetId, applicationName, title,
                "PENDING", createdAt, counts.approvalsReceived(), counts.approvalsRequired(),
                counts.decidedBy());
    }

    private List<String> approvedBy(List<ApprovalDecision> decisions) {
        return new ArrayList<>(decisions.stream()
                .filter(d -> d.getDecision() == ApprovalDecision.Decision.APPROVED)
                .map(ApprovalDecision::getDecidedBy)
                .collect(LinkedHashSet::new, LinkedHashSet::add, LinkedHashSet::addAll));
    }

    private String requireKnownTargetType(String targetType) {
        if (targetType == null) {
            throw new IllegalArgumentException("Target type is required");
        }
        String type = targetType.trim().toUpperCase();
        if (!TARGET_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unknown approval target type: " + targetType);
        }
        return type;
    }
}
