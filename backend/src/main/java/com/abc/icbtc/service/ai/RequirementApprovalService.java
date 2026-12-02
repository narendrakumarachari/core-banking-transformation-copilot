package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.RequirementAnalysis;
import com.abc.icbtc.repository.RequirementAnalysisRepository;
import com.abc.icbtc.service.ApprovalService;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Human gate for requirement analyses (target type REQUIREMENT_ANALYSIS):
 * decisions go through the shared {@link ApprovalService} (approval policy,
 * two approvers for HIGH-risk applications, delegation, audit, event), and the
 * pending analyses appear in the common approval queue.
 */
@Service
public class RequirementApprovalService implements ApprovalService.PendingApprovalSource {

    public static final String TARGET_TYPE = "REQUIREMENT_ANALYSIS";

    private final RequirementAnalysisRepository repository;
    private final ApprovalService approvalService;

    public RequirementApprovalService(RequirementAnalysisRepository repository,
                                      @org.springframework.context.annotation.Lazy ApprovalService approvalService) {
        this.repository = repository;
        this.approvalService = approvalService;
    }

    @Override
    public List<Item> pending() {
        return repository.findByStatus(RequirementAnalysis.Status.PENDING).stream()
                .map(r -> new Item(TARGET_TYPE, r.getId(), r.getApplicationName(),
                        "Requirement impact: " + r.getTitle(), r.getCreatedAt()))
                .toList();
    }

    @Transactional
    public ApprovalService.DecisionOutcome decide(Long id, String username, String decision, String reason) {
        RequirementAnalysis r = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Requirement analysis " + id + " not found"));
        if (r.getStatus() != RequirementAnalysis.Status.PENDING) {
            throw new IllegalArgumentException("Requirement analysis " + id + " is already " + r.getStatus());
        }
        ApprovalService.DecisionOutcome outcome = approvalService.decide(TARGET_TYPE, id, r.getApplicationName(),
                username, decision, reason);
        if ("APPROVED".equals(outcome.finalStatus())) {
            r.setStatus(RequirementAnalysis.Status.APPROVED);
        } else if ("REJECTED".equals(outcome.finalStatus())) {
            r.setStatus(RequirementAnalysis.Status.REJECTED);
        }
        repository.save(r);
        return outcome;
    }
}
