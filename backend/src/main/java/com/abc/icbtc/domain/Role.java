package com.abc.icbtc.domain;

/**
 * Roles for the ICBTC platform, enforcing least privilege. A user's role is
 * stored on the {@link User} entity and is carried in the JWT as a claim.
 */
public enum Role {
    BUSINESS_ANALYST,
    SOLUTION_ARCHITECT,
    DEVELOPER,
    DATA_ENGINEER,
    QA_ENGINEER,
    PROJECT_MANAGER,
    COMPLIANCE_OFFICER,
    ADMINISTRATOR
}
