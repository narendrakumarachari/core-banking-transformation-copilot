package com.abc.icbtc.service;

import com.abc.icbtc.web.dto.ApplicationSummary;
import org.springframework.stereotype.Service;

/**
 * How many distinct human approvals an item needs before it is APPROVED.
 *
 * <ul>
 *   <li>HIGH-risk application: <b>2 distinct approvers</b> — no single
 *       person can push a high-risk modernization decision through alone.
 *   <li>Any other risk level (MEDIUM, LOW, or an application not found in
 *       the inventory): <b>1 approver</b>.
 * </ul>
 *
 * <p>Any single REJECTED decision rejects the item immediately, whatever
 * the required count. A user cannot approve the same item twice — the
 * second attempt is rejected with 400 by {@link ApprovalService}.
 */
@Service
public class ApprovalPolicy {

    /** Approvals required for a HIGH-risk application. */
    public static final int HIGH_RISK_REQUIRED = 2;

    /** Approvals required for any other application. */
    public static final int DEFAULT_REQUIRED = 1;

    private final ApplicationInventoryService inventoryService;

    public ApprovalPolicy(ApplicationInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    public int requiredApprovals(String applicationName) {
        if (applicationName == null) {
            return DEFAULT_REQUIRED;
        }
        return inventoryService.listApplications().stream()
                .filter(a -> a.name().equalsIgnoreCase(applicationName.trim()))
                .findFirst()
                .map(ApplicationSummary::riskLevel)
                .map(level -> "HIGH".equalsIgnoreCase(level) ? HIGH_RISK_REQUIRED : DEFAULT_REQUIRED)
                .orElse(DEFAULT_REQUIRED);
    }
}
