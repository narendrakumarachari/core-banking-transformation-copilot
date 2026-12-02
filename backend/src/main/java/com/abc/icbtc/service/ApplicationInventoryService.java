package com.abc.icbtc.service;

import com.abc.icbtc.web.dto.ApplicationSummary;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Synthetic application inventory. In this is replaced by
 * the persisted application inventory built from real legacy analysis; the
 * DTO and endpoint contract are already final.
 */
@Service
public class ApplicationInventoryService {

    public List<ApplicationSummary> listApplications() {
        return List.of(
                new ApplicationSummary(1L, "Savings Account", "Accounts", "ANALYZED", "MEDIUM", "REFACTOR"),
                new ApplicationSummary(2L, "Payment Engine", "Payments", "IN_MODERNIZATION", "HIGH", "RE_ARCHITECT"),
                new ApplicationSummary(3L, "Loan Management", "Lending", "ANALYZED", "HIGH", "REFACTOR"),
                new ApplicationSummary(4L, "Customer Onboarding", "Customer", "NOT_STARTED", "MEDIUM", "REPLACE"),
                new ApplicationSummary(5L, "Batch Processing", "Operations", "IN_MODERNIZATION", "LOW", "REPLATFORM"),
                new ApplicationSummary(6L, "Internet Banking", "Channels", "NOT_STARTED", "MEDIUM", "REFACTOR"),
                new ApplicationSummary(7L, "Core Ledger", "Accounts", "IN_MODERNIZATION", "HIGH", "RE_ARCHITECT"),
                new ApplicationSummary(8L, "ATM Switch", "Channels", "ANALYZED", "LOW", "REHOST")
        );
    }
}
