import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import Risks from './Risks'
import Readiness from './Readiness'
import TestCases from './TestCases'
import Recommendations from './Recommendations'
import MigrationMappings from './MigrationMappings'
import ApiPlans from './ApiPlans'
import Customers from './Customers'
import Accounts from './Accounts'
import Loans from './Loans'
import Applications from './Applications'
import AuditHistory from './AuditHistory'
import Administration from './Administration'
import LegacyAnalysis from './LegacyAnalysis'

/**
 * page-render tests. Fixtures are LIVE payloads
 * captured from a real jar run, passed through the real
 * normalisers — the same pattern as AgentPages.test.tsx. Sources:
 * /tmp/coord-live2/ (risk-items.json, readiness-list.json, test-cases.json,
 * recommendations.json, mappings-pe.json, api-plans2.json, customers.json,
 * accounts.json, loans.json, legacy-seeded.json, reconciliation.json,
 * audit.json). The aggregate risk assessment (6 factors, 4 mitigations),
 * the application inventory and the transaction rows were captured the
 * same day from the same running jar (no capture file was supplied).
 * Fixtures: risk items are the 6 live rows
 * (RSK-001..006, 2 CRITICAL / 1 HIGH / 3 MEDIUM, owners are roles, not
 * emails); readiness is the live assessment (score 21, 1 of 13 checks
 * completed, NO-GO); test cases are all 18 live rows (10 categories,
 * 11 overdraft scenarios, requirementRef null on 8); the recommendation
 * is the single live REPLACE for Internet Banking (effort "M",
 * confidence 0.63, live disclaimer); mappings are the 6 live
 * AI_SUGGESTED rows for Payment Engine; API plans are the 3 live rows
 * (openApiSpec starts "openapi: 3.0.3"); customers are the 6 live rows
 * (all KYC NOT_STARTED); accounts are the 10 live rows; loans are the
 * 3 live rows (LOAN-1001 EMI 2370.51); the legacy run is the seeded
 * run (6 graph nodes / 5 edges, 5 patterns, 3 evidence entries);
 * reconciliation is the live report (10 accounts checked, 10
 * discrepancies, total 374417.08); audit is the 14 live events.
 * What these tests pin: that the pages render every live contract field
 * (and keep rendering the old ones) instead of silently dropping them,
 * which is how defects happened.
 *
 * LIVE GAPS the fixtures deliberately do NOT paper over (see the tests):
 * - Legacy evidence `line` arrives as a JSON STRING ("9") — the backend
 *   evidence map is String→String — and normaliser used to
 *   coerce it with num() to 0, so the page showed "PAY-SETTLE.cbl:0".
 *   Fixed (lineNum() in
 *   normalizeLegacyFindings parses numeric strings); the test now pins
 *   the rendered line numbers (PAY-SETTLE.cbl:9/:10/:11).
 * - The transactions fixture mixes account 1's seeded rows with account
 *   2's live TRANSFER_OUT row (debit/credit coverage); the mock returns
 *   the same list for any account — a test simplification.
 */
const fixtures = vi.hoisted(() => ({
  applications: [
    {
        "id": 1,
        "name": "Payment Engine",
        "domain": "Payments",
        "status": "IN_MODERNIZATION",
        "riskLevel": "HIGH",
        "modernizationStrategy": "RE_ARCHITECT"
    },
    {
        "id": 2,
        "name": "Savings Account",
        "domain": "Accounts",
        "status": "ANALYZED",
        "riskLevel": "MEDIUM",
        "modernizationStrategy": "REFACTOR"
    }
],
  risk: {
    "id": 1,
    "applicationName": "Payment Engine",
    "score": 95,
    "level": "HIGH",
    "factors": [
        {
            "factor": "Inventory risk level HIGH",
            "points": 30
        },
        {
            "factor": "Legacy complexity 9/10",
            "points": 27
        },
        {
            "factor": "COBOL codebase",
            "points": 10
        },
        {
            "factor": "SOAP endpoint",
            "points": 8
        },
        {
            "factor": "3 hardcoded business rule(s)",
            "points": 15
        },
        {
            "factor": "Share of 5 open critical defects",
            "points": 5
        }
    ],
    "mitigations": [
        "Plan the COBOL exit: approve the modernization recommendation before the next release.",
        "Replace the SOAP endpoint with the REST design from the approved API plan.",
        "Extract the hardcoded business rules into configuration so changes do not need a code release.",
        "Split the re-architecture into small, independently testable steps."
    ],
    "assessedBy": "admin@abcbank.demo",
    "assessedAt": "2026-11-22T03:52:33.011042Z"
},
  riskItems: [
    {
        "id": 1,
        "assessmentId": 1,
        "riskId": "RSK-001",
        "category": "operational",
        "description": "Inventory risk level HIGH (30 risk points)",
        "severity": "CRITICAL",
        "probability": "HIGH",
        "businessImpact": "Contributes 30 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"Inventory risk level HIGH\" scored 30 points for Payment Engine.",
        "mitigation": "Review this risk with the application owner and record a mitigation plan before the next modernization milestone.",
        "owner": "PROJECT_MANAGER",
        "status": "OPEN"
    },
    {
        "id": 2,
        "assessmentId": 1,
        "riskId": "RSK-002",
        "category": "technology",
        "description": "Legacy complexity 9/10 (27 risk points)",
        "severity": "CRITICAL",
        "probability": "HIGH",
        "businessImpact": "Contributes 27 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"Legacy complexity 9/10\" scored 27 points for Payment Engine.",
        "mitigation": "Split the re-architecture into small, independently testable steps.",
        "owner": "SOLUTION_ARCHITECT",
        "status": "OPEN"
    },
    {
        "id": 3,
        "assessmentId": 1,
        "riskId": "RSK-003",
        "category": "technology",
        "description": "COBOL codebase (10 risk points)",
        "severity": "MEDIUM",
        "probability": "HIGH",
        "businessImpact": "Contributes 10 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"COBOL codebase\" scored 10 points for Payment Engine.",
        "mitigation": "Plan the COBOL exit: approve the modernization recommendation before the next release.",
        "owner": "SOLUTION_ARCHITECT",
        "status": "OPEN"
    },
    {
        "id": 4,
        "assessmentId": 1,
        "riskId": "RSK-004",
        "category": "dependency",
        "description": "SOAP endpoint (8 risk points)",
        "severity": "MEDIUM",
        "probability": "HIGH",
        "businessImpact": "Contributes 8 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"SOAP endpoint\" scored 8 points for Payment Engine.",
        "mitigation": "Replace the SOAP endpoint with the REST design from the approved API plan.",
        "owner": "SOLUTION_ARCHITECT",
        "status": "OPEN"
    },
    {
        "id": 5,
        "assessmentId": 1,
        "riskId": "RSK-005",
        "category": "operational",
        "description": "3 hardcoded business rule(s) (15 risk points)",
        "severity": "HIGH",
        "probability": "HIGH",
        "businessImpact": "Contributes 15 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"3 hardcoded business rule(s)\" scored 15 points for Payment Engine.",
        "mitigation": "Extract the hardcoded business rules into configuration so changes do not need a code release.",
        "owner": "PROJECT_MANAGER",
        "status": "OPEN"
    },
    {
        "id": 6,
        "assessmentId": 1,
        "riskId": "RSK-006",
        "category": "operational",
        "description": "Share of 5 open critical defects (5 risk points)",
        "severity": "MEDIUM",
        "probability": "HIGH",
        "businessImpact": "Contributes 5 of the 95/100 risk score (HIGH) for Payment Engine; it raises the cost, delay or failure risk of modernizing this application.",
        "evidence": "Risk assessment 1: factor \"Share of 5 open critical defects\" scored 5 points for Payment Engine.",
        "mitigation": "Review this risk with the application owner and record a mitigation plan before the next modernization milestone.",
        "owner": "PROJECT_MANAGER",
        "status": "OPEN"
    }
],
  readiness: {
    "id": 1,
    "applicationName": "Payment Engine",
    "score": 21,
    "dimensions": {
        "codeAnalysability": 10,
        "riskInverted": 5,
        "dataMigration": 50,
        "testReadiness": 50,
        "recommendationDecided": 0,
        "weights": {
            "codeAnalysability": 0.25,
            "riskInverted": 0.25,
            "dataMigration": 0.2,
            "testReadiness": 0.15,
            "recommendationDecided": 0.15
        }
    },
    "assessedBy": "admin@abcbank.demo",
    "assessedAt": "2026-11-22T03:52:33.241111Z",
    "checklist": [
        {
            "item": "business requirements approval",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "application analysis completion",
            "status": "COMPLETED",
            "detail": "legacy code analysis completed at 2026-11-22T03:52:34.095321Z"
        },
        {
            "item": "architecture approval",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "data mapping approval",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "migration validation",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "code review",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "unit testing",
            "status": "PENDING",
            "detail": "0 of 2 unit test case(s) approved"
        },
        {
            "item": "integration testing",
            "status": "PENDING",
            "detail": "0 of 4 integration test case(s) approved"
        },
        {
            "item": "regression testing",
            "status": "PENDING",
            "detail": "0 of 1 regression test case(s) approved"
        },
        {
            "item": "security assessment",
            "status": "PENDING",
            "detail": "0 of 3 security test case(s) approved"
        },
        {
            "item": "regulatory review",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "operational readiness",
            "status": "PENDING",
            "detail": "no record yet"
        },
        {
            "item": "open critical risks",
            "status": "FAILED",
            "detail": "2 open critical risk(s)"
        }
    ],
    "openRisks": [
        "RSK-001: Inventory risk level HIGH (30 risk points)",
        "RSK-002: Legacy complexity 9/10 (27 risk points)",
        "RSK-005: 3 hardcoded business rule(s) (15 risk points)"
    ],
    "requiredApprovals": [
        "Deposit increases the account balance",
        "Deposit then withdrawal moves the balance by the net amount",
        "Overdraft withdrawal is rejected and the balance is unchanged",
        "Unauthenticated request is rejected",
        "Analyst cannot approve a recommendation",
        "Blank knowledge question is rejected",
        "Replacement REST endpoint accepts the legacy SOAP payload",
        "COBOL batch output matches the new batch output row-for-row",
        "Overdraft: withdrawal within the available balance succeeds",
        "Overdraft: withdrawal above the available balance is rejected",
        "Overdraft: zero-amount withdrawal is rejected",
        "Overdraft: negative-amount withdrawal is rejected",
        "Overdraft: duplicate withdrawal submission is visible, not silently merged",
        "Overdraft: concurrent withdrawals never overdraw the account",
        "Overdraft: withdrawal on a non-existent account returns 404",
        "Overdraft: network failure mid-post leaves no orphan posting",
        "Overdraft: timed-out withdrawal posts nothing partial",
        "Overdraft: retry after a timeout posts exactly once"
    ],
    "nextActions": [
        "Complete business requirements approval: no record yet",
        "Complete architecture approval: no record yet",
        "Complete data mapping approval: no record yet",
        "Complete migration validation: no record yet",
        "Complete code review: no record yet",
        "Complete unit testing: 0 of 2 unit test case(s) approved",
        "Complete integration testing: 0 of 4 integration test case(s) approved",
        "Complete regression testing: 0 of 1 regression test case(s) approved",
        "Complete security assessment: 0 of 3 security test case(s) approved",
        "Complete regulatory review: no record yet",
        "Complete operational readiness: no record yet",
        "Resolve open critical risks: 2 open critical risk(s)"
    ],
    "goLiveRecommendation": "NO-GO — 1 of 13 readiness checks failed: open critical risks",
    "disclaimer": "A go-live recommendation is never production authorization."
},
  testCases: [
    {
        "id": 1,
        "applicationName": "Payment Engine",
        "name": "Deposit increases the account balance",
        "category": "UNIT",
        "steps": "1. Log in as admin. 2. GET /api/v1/accounts/1 and note the balance. 3. POST /api/v1/accounts/1/transactions {type: DEPOSIT, amount: 100}.",
        "expectedResult": "201 with a COMPLETED transaction; GET /api/v1/accounts/1 shows the balance up by exactly 100.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testDepositIncreasesBalance() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 201 with a COMPLETED transaction; GET /api/v1/accounts/1 shows the balance up by exactly 100.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"DEPOSIT\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(201).body(\"status\", equalTo(\"COMPLETED\"));",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- expect starting balance + 100",
        "requirementRef": null,
        "coverageNote": "Covers the unit behaviour: Deposit increases the account balance.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.338664Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 2,
        "applicationName": "Payment Engine",
        "name": "Deposit then withdrawal moves the balance by the net amount",
        "category": "INTEGRATION",
        "steps": "1. Log in as admin. 2. Deposit 100 into account 1. 3. Withdraw 40 from account 1. 4. GET /api/v1/accounts/1.",
        "expectedResult": "Both posts return 201; the final balance is the starting balance + 60.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testDepositThenWithdrawalMovesBalanceByNetAmount() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Both posts return 201; the final balance is the starting balance + 60.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"DEPOSIT\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 40))\n    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- expect starting balance + 60",
        "requirementRef": null,
        "coverageNote": "Covers the integration behaviour: Deposit then withdrawal moves the balance by the net amount.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.341011Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 3,
        "applicationName": "Payment Engine",
        "name": "Overdraft withdrawal is rejected and the balance is unchanged",
        "category": "BOUNDARY",
        "steps": "1. Log in as admin. 2. Note the balance of account 1. 3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 999999}. 4. GET /api/v1/accounts/1.",
        "expectedResult": "The withdrawal returns 400 with an insufficient-funds error; the balance is unchanged.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftWithdrawalRejectedBalanceUnchanged() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: The withdrawal returns 400 with an insufficient-funds error; the balance is unchanged.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 999999))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(400);",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- expect unchanged",
        "requirementRef": null,
        "coverageNote": "Covers the boundary behaviour: Overdraft withdrawal is rejected and the balance is unchanged.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.342018Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 4,
        "applicationName": "Payment Engine",
        "name": "Unauthenticated request is rejected",
        "category": "SECURITY",
        "steps": "1. GET /api/v1/dashboard/summary with no Authorization header.",
        "expectedResult": "401 with the structured ApiError body; no data is returned.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testUnauthenticatedRequestRejected() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 401 with the structured ApiError body; no data is returned.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().when().get(\"/api/v1/dashboard/summary\").then().statusCode(401);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM audit_events WHERE action = 'LOGIN' AND username = 'anonymous'; -- expect 0",
        "requirementRef": null,
        "coverageNote": "Covers the security behaviour: Unauthenticated request is rejected.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.343181Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 5,
        "applicationName": "Payment Engine",
        "name": "Analyst cannot approve a recommendation",
        "category": "SECURITY",
        "steps": "1. Log in as analyst@abcbank.demo. 2. POST /api/v1/recommendations/{id}/approve for a PENDING recommendation.",
        "expectedResult": "403 with the ApiError body (\"Forbidden\"); the recommendation stays PENDING. Must be checked live, not only in MockMvc.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testAnalystCannotApproveRecommendation() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 403 with the ApiError body (\"Forbidden\"); the recommendation stays PENDING. Must be checked live, not only in MockMvc.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(analystToken)\n    .when().post(\"/api/v1/recommendations/{id}/approve\")\n    .then().statusCode(403);",
        "sqlValidationQuery": "SELECT status FROM recommendations WHERE id = {id}; -- expect PENDING",
        "requirementRef": null,
        "coverageNote": "Covers the security behaviour: Analyst cannot approve a recommendation.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.389086Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 6,
        "applicationName": "Payment Engine",
        "name": "Blank knowledge question is rejected",
        "category": "UNIT",
        "steps": "1. Log in as admin. 2. POST /api/v1/knowledge/ask {question: \"\"}.",
        "expectedResult": "400 with a validation error; no KNOWLEDGE_ASK audit event is written.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testBlankKnowledgeQuestionRejected() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 400 with a validation error; no KNOWLEDGE_ASK audit event is written.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON).body(Map.of(\"question\", \"\"))\n    .when().post(\"/api/v1/knowledge/ask\").then().statusCode(400);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM ask_records WHERE question = ''; -- expect 0",
        "requirementRef": null,
        "coverageNote": "Covers the unit behaviour: Blank knowledge question is rejected.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.390216Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 7,
        "applicationName": "Payment Engine",
        "name": "Replacement REST endpoint accepts the legacy SOAP payload",
        "category": "INTEGRATION",
        "steps": "1. Take one recorded SOAP request for Payment Engine. 2. Translate it to the equivalent REST call from the approved API plan. 3. Compare the responses field by field.",
        "expectedResult": "The REST response carries the same business outcome and fields as the SOAP response.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testReplacementRestAcceptsLegacySoapPayload() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: The REST response carries the same business outcome and fields as the SOAP response.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n// Translate one recorded SOAP request to the equivalent REST call (see API plan)\ngiven().auth().oauth2(token).contentType(JSON).body(restPayload)\n    .when().post(restPath).then().statusCode(201);",
        "sqlValidationQuery": "-- Compare the REST response field by field with the recorded SOAP response.",
        "requirementRef": null,
        "coverageNote": "Covers the integration behaviour: Replacement REST endpoint accepts the legacy SOAP payload.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.391276Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 8,
        "applicationName": "Payment Engine",
        "name": "COBOL batch output matches the new batch output row-for-row",
        "category": "INTEGRATION",
        "steps": "1. Run the legacy COBOL batch on the seeded data and capture its output. 2. Run the replacement batch on the same data. 3. Diff the outputs.",
        "expectedResult": "Zero differences; every row, total and status code matches.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testCobolBatchOutputMatchesRowForRow() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Zero differences; every row, total and status code matches.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n// Batch comparison is a file diff, not an API call: run both batches on the seeded data and diff.",
        "sqlValidationQuery": "-- Compare batch output totals against the seeded transactions.",
        "requirementRef": null,
        "coverageNote": "Covers the integration behaviour: COBOL batch output matches the new batch output row-for-row.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.392319Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 9,
        "applicationName": "Payment Engine",
        "name": "Overdraft: withdrawal within the available balance succeeds",
        "category": "FUNCTIONAL",
        "steps": "1. Log in as admin. 2. GET /api/v1/accounts/1 and note the balance. 3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 500} where the balance is at least 500. 4. GET /api/v1/accounts/1.",
        "expectedResult": "201 with a COMPLETED transaction; the balance is down by exactly 500.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftSufficientFundsWithdraws() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 201 with a COMPLETED transaction; the balance is down by exactly 500.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 500))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(201).body(\"status\", equalTo(\"COMPLETED\"));",
        "sqlValidationQuery": "SELECT balance, available_balance FROM accounts WHERE id = 1; -- expect starting balance - 500",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Happy path: a withdrawal inside the available balance succeeds.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.393277Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 10,
        "applicationName": "Payment Engine",
        "name": "Overdraft: withdrawal above the available balance is rejected",
        "category": "BOUNDARY",
        "steps": "1. Log in as admin. 2. Note the balance of account 1. 3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: balance + 1}. 4. GET /api/v1/accounts/1.",
        "expectedResult": "400 with an insufficient-funds error; the balance and available balance are unchanged.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftInsufficientFundsRejected() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 400 with an insufficient-funds error; the balance and available balance are unchanged.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", balance + 1))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(400);",
        "sqlValidationQuery": "SELECT balance, available_balance FROM accounts WHERE id = 1; -- expect unchanged",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Boundary: withdrawing one unit more than the available balance is rejected.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.394163Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 11,
        "applicationName": "Payment Engine",
        "name": "Overdraft: zero-amount withdrawal is rejected",
        "category": "NEGATIVE",
        "steps": "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 0}.",
        "expectedResult": "400 with a validation error (amount must be greater than zero); no transaction is created.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftZeroAmountRejected() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 400 with a validation error (amount must be greater than zero); no transaction is created.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 0))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(400);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND amount = 0; -- expect 0",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Negative: a zero-amount withdrawal is not a valid posting.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.395174Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 12,
        "applicationName": "Payment Engine",
        "name": "Overdraft: negative-amount withdrawal is rejected",
        "category": "NEGATIVE",
        "steps": "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: -50}.",
        "expectedResult": "400 with a validation error (amount must be greater than zero); no transaction is created and the balance is unchanged.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftNegativeAmountRejected() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 400 with a validation error (amount must be greater than zero); no transaction is created and the balance is unchanged.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", -50))\n    .when().post(\"/api/v1/accounts/1/transactions\")\n    .then().statusCode(400);",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- expect unchanged",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Negative: a negative amount must never increase the balance.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.396051Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 13,
        "applicationName": "Payment Engine",
        "name": "Overdraft: duplicate withdrawal submission is visible, not silently merged",
        "category": "INTEGRATION",
        "steps": "1. Log in as admin. 2. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 100} twice with the same client reference. 3. GET /api/v1/accounts/1/transactions.",
        "expectedResult": "Both submissions return 201 and two transactions exist: the API has no idempotency key, so duplicate protection is a known gap to fix before go-live — the case records it.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftDuplicateSubmissionVisible() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Both submissions return 201 and two transactions exist: the API has no idempotency key, so duplicate protection is a known gap to fix before go-live — the case records it.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 2 until idempotency lands",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Integration: a duplicate submission is not silently merged (known idempotency gap).",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.396912Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 14,
        "applicationName": "Payment Engine",
        "name": "Overdraft: concurrent withdrawals never overdraw the account",
        "category": "PERFORMANCE",
        "steps": "1. Log in as admin. 2. Note the balance B of account 1. 3. Fire two WITHDRAWAL requests of B each at the same time. 4. GET /api/v1/accounts/1.",
        "expectedResult": "The balance never goes below zero: at most one withdrawal succeeds and the other is rejected with 400.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftConcurrentWithdrawalsNeverOverdraw() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: The balance never goes below zero: at most one withdrawal succeeds and the other is rejected with 400.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n// Fire two identical withdrawal requests concurrently (e.g. with an ExecutorService)\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", balance))\n    .when().post(\"/api/v1/accounts/1/transactions\");",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- expect >= 0 and at most one withdrawal of the full balance",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Performance / concurrency: simultaneous withdrawals cannot drive the balance negative.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.397780Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 15,
        "applicationName": "Payment Engine",
        "name": "Overdraft: withdrawal on a non-existent account returns 404",
        "category": "SECURITY",
        "steps": "1. Log in as admin. 2. POST /api/v1/accounts/999999/transactions {type: WITHDRAWAL, amount: 100}.",
        "expectedResult": "404 with the structured ApiError body; no transaction is created and no account data leaks.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftInvalidAccountReturns404() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: 404 with the structured ApiError body; no transaction is created and no account data leaks.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/999999/transactions\")\n    .then().statusCode(404);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM transactions WHERE account_id = 999999; -- expect 0",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Security: an invalid account id reveals nothing and creates nothing.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.398687Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 16,
        "applicationName": "Payment Engine",
        "name": "Overdraft: network failure mid-post leaves no orphan posting",
        "category": "DATA_MIGRATION",
        "steps": "1. Log in as admin. 2. Note the balance of account 1. 3. Drop the response of a WITHDRAWAL post (simulated network failure). 4. Reconcile: GET /api/v1/banking/reconciliation and the account's transactions.",
        "expectedResult": "Reconciliation shows no orphan posting: the withdrawal posted exactly once or not at all, and the balance matches the transaction log.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftNetworkFailureLeavesNoOrphanPosting() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Reconciliation shows no orphan posting: the withdrawal posted exactly once or not at all, and the balance matches the transaction log.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n// Drop the response (e.g. with a proxy fault) and then reconcile:\ngiven().auth().oauth2(token).when().get(\"/api/v1/banking/reconciliation\")\n    .then().statusCode(200);",
        "sqlValidationQuery": "SELECT balance FROM accounts WHERE id = 1; -- must equal the signed sum of its COMPLETED transactions plus opening balance",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Data integrity: a failed post must not leave the ledger and the log out of step.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.399568Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 17,
        "applicationName": "Payment Engine",
        "name": "Overdraft: timed-out withdrawal posts nothing partial",
        "category": "API",
        "steps": "1. Log in as admin. 2. POST a WITHDRAWAL with a short client timeout. 3. After the timeout, GET /api/v1/accounts/1/transactions.",
        "expectedResult": "Either exactly one COMPLETED withdrawal exists or none does — never a partial posting.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftTimeoutPostsNothingPartial() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Either exactly one COMPLETED withdrawal exists or none does — never a partial posting.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\"); // client times out",
        "sqlValidationQuery": "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 0 or 1, never a partial row",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "API: a client-side timeout must not leave a partial posting behind.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.401039Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 18,
        "applicationName": "Payment Engine",
        "name": "Overdraft: retry after a timeout posts exactly once",
        "category": "REGRESSION",
        "steps": "1. Log in as admin. 2. POST a WITHDRAWAL that times out client-side. 3. Retry the identical withdrawal once. 4. GET /api/v1/accounts/1/transactions.",
        "expectedResult": "Exactly one withdrawal exists in the log (regression test for the double-post defect); the retry is recognised as the same posting or the second attempt is rejected.",
        "junitTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\n@Test\nvoid testOverdraftRetryAfterTimeoutPostsOnce() {\n    // Given: the preconditions in the test-case steps.\n    // When: execute the steps.\n    // Then: Exactly one withdrawal exists in the log (regression test for the double-post defect); the retry is recognised as the same posting or the second attempt is rejected.\n    // TODO: fill in the Given/When/Then with the real fixture data.\n}",
        "apiAutomationTemplate": "// Generated template — produced by the Testing Agent (demo/mock). Verify before use; it is a starting point, not a validated test.\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\"); // times out\ngiven().auth().oauth2(token).contentType(JSON)\n    .body(Map.of(\"type\", \"WITHDRAWAL\", \"amount\", 100))\n    .when().post(\"/api/v1/accounts/1/transactions\").then().statusCode(201);",
        "sqlValidationQuery": "SELECT COUNT(*) FROM transactions WHERE account_id = 1 AND type = 'WITHDRAWAL' AND amount = 100; -- expect 1 after the retry",
        "requirementRef": "OVERDRAFT-001",
        "coverageNote": "Regression: retrying a timed-out withdrawal must not double-post.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.402375Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    }
],
  recommendations: [
    {
        "id": 1,
        "applicationName": "Internet Banking",
        "agentType": "modernization-recommendation",
        "strategy": "REPLACE",
        "rationale": "Work has not started and there is no reusable code (no samples, no dependencies), so replacing the capability with a modern product is cheaper than rebuilding it from inventory data alone. No code samples were available, so this rests on inventory data only. Current strategy is REFACTOR; this recommendation differs from it. Risk level MEDIUM, complexity 4/10 (No code samples — complexity estimated from inventory risk level (MEDIUM)). Risk flags: No code samples available — recommendation based on inventory data only.",
        "evidence": {
            "languages": [],
            "totalLines": 0,
            "patterns": [],
            "businessRules": [],
            "dependencies": [],
            "complexityScore": 4,
            "riskFlags": [
                "No code samples available — recommendation based on inventory data only"
            ],
            "hasSamples": false,
            "currentStrategy": "REFACTOR",
            "riskLevel": "MEDIUM",
            "status": "NOT_STARTED"
        },
        "effort": "M",
        "confidence": 0.63,
        "benefits": [
            "Modern off-the-shelf capability with vendor support",
            "No legacy code to untangle",
            "Faster time to value than a rebuild"
        ],
        "risks": [
            "Vendor lock-in and licensing cost",
            "Data migration from the legacy store is still required",
            "Fit gaps may need customisation"
        ],
        "dependencies": [
            "An approved data-migration mapping for the legacy data",
            "The replacement product's API plan"
        ],
        "estimateDisclaimer": "AI-generated estimate — not a validated project commitment.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:52:33.522296Z",
        "approvalsReceived": 0,
        "approvalsRequired": 1
    }
],
  mappings: [
    {
        "id": 1,
        "applicationName": "Payment Engine",
        "sourceField": "TXN_ID",
        "targetEntity": "Transaction",
        "targetField": "id",
        "transformation": "LOOKUP: legacy transaction id becomes the transaction reference",
        "confidence": 0.8,
        "sourceType": "CHAR(20)",
        "targetType": "BIGINT",
        "aiExplanation": "AI-suggested mapping: LOOKUP: legacy transaction id becomes the transaction reference. Source type CHAR(20) maps to target type BIGINT with confidence 0.80. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.424773Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 2,
        "applicationName": "Payment Engine",
        "sourceField": "TXN_AMT",
        "targetEntity": "Transaction",
        "targetField": "amount",
        "transformation": "TYPE_CONVERSION: legacy amount is integer cents, divide by 100",
        "confidence": 0.85,
        "sourceType": "INTEGER (cents)",
        "targetType": "DECIMAL(19,2)",
        "aiExplanation": "AI-suggested mapping: TYPE_CONVERSION: legacy amount is integer cents, divide by 100. Source type INTEGER (cents) maps to target type DECIMAL(19,2) with confidence 0.85. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.426900Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 3,
        "applicationName": "Payment Engine",
        "sourceField": "TXN_DATE",
        "targetEntity": "Transaction",
        "targetField": "createdAt",
        "transformation": "TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO timestamp",
        "confidence": 0.85,
        "sourceType": "CHAR(8) YYYYMMDD",
        "targetType": "TIMESTAMP",
        "aiExplanation": "AI-suggested mapping: TYPE_CONVERSION: legacy date YYYYMMDD becomes an ISO timestamp. Source type CHAR(8) YYYYMMDD maps to target type TIMESTAMP with confidence 0.85. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.427702Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 4,
        "applicationName": "Payment Engine",
        "sourceField": "ACCT_NO",
        "targetEntity": "Transaction",
        "targetField": "account.accountNumber",
        "transformation": "LOOKUP: resolve the account by legacy account number",
        "confidence": 0.8,
        "sourceType": "CHAR(20)",
        "targetType": "VARCHAR(20)",
        "aiExplanation": "AI-suggested mapping: LOOKUP: resolve the account by legacy account number. Source type CHAR(20) maps to target type VARCHAR(20) with confidence 0.80. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.428454Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 5,
        "applicationName": "Payment Engine",
        "sourceField": "TXN_TYPE",
        "targetEntity": "Transaction",
        "targetField": "type",
        "transformation": "LOOKUP: D=DEPOSIT, W=WITHDRAWAL, T=TRANSFER, P=PAYMENT; unknown codes quarantined",
        "confidence": 0.8,
        "sourceType": "CHAR(2) code",
        "targetType": "VARCHAR(20) enum",
        "aiExplanation": "AI-suggested mapping: LOOKUP: D=DEPOSIT, W=WITHDRAWAL, T=TRANSFER, P=PAYMENT; unknown codes quarantined. Source type CHAR(2) code maps to target type VARCHAR(20) enum with confidence 0.80. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.429272Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 6,
        "applicationName": "Payment Engine",
        "sourceField": "TXN_STATUS",
        "targetEntity": "Transaction",
        "targetField": "status",
        "transformation": "LOOKUP: C=COMPLETED, P=PENDING, F=FAILED; unknown codes quarantined",
        "confidence": 0.8,
        "sourceType": "CHAR(2) code",
        "targetType": "VARCHAR(20) enum",
        "aiExplanation": "AI-suggested mapping: LOOKUP: C=COMPLETED, P=PENDING, F=FAILED; unknown codes quarantined. Source type CHAR(2) code maps to target type VARCHAR(20) enum with confidence 0.80. Review the transformation before approving.",
        "validationStatus": "UNVALIDATED",
        "status": "AI_SUGGESTED",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.430025Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    }
],
  apiPlans: [
    {
        "id": 1,
        "applicationName": "Payment Engine",
        "legacyInterface": "SOAP SubmitPayment (PAY-001)",
        "httpMethod": "POST",
        "restPath": "/api/v1/accounts/{id}/transactions",
        "description": "Replaces the SOAP payment submission. Request: {type: DEPOSIT|WITHDRAWAL|TRANSFER_OUT|PAYMENT, amount, description}. Response: Transaction {id, transactionRef, accountId, type, amount, status}. Auth: JWT Bearer required; overdrafts are rejected with 400.",
        "openApiSpec": "# Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\nopenapi: 3.0.3\ninfo:\n  title: ICBTC Payment Engine API (generated template)\n  version: 1.0.0\npaths:\n  /api/v1/accounts/{id}/transactions:\n    post:\n      summary: SOAP SubmitPayment (PAY-001)\n      operationId: postAccountTransaction\n      security:\n        - bearerAuth: []\n      responses:\n        '200':\n          description: Success\n        '400':\n          description: Validation failed\n        '401':\n          description: Unauthenticated\n        '403':\n          description: Forbidden\ncomponents:\n  securitySchemes:\n    bearerAuth:\n      type: http\n      scheme: bearer\n      bearerFormat: JWT\n",
        "controllerTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n@RestController\n@RequestMapping(\"/api/v1/accounts\")\npublic class AccountTransactionController {\n\n    private final AccountTransactionService service;\n\n    public AccountTransactionController(AccountTransactionService service) {\n        this.service = service;\n    }\n\n    @PostMapping(\"{id}/transactions\")\n    public ResponseEntity<AccountTransactionResponse> createAccountTransaction(\n            @Valid @RequestBody AccountTransactionRequest request) {\n        // TODO: delegate to AccountTransactionService and map the result.\n        return ResponseEntity.ok(service.createAccountTransaction(request));\n    }\n}\n",
        "dtoTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Request DTO for POST /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionRequest(\n        // TODO: copy the request fields from the plan description.\n        String placeholder) {\n}\n\n/** Response DTO for POST /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionResponse(\n        // TODO: copy the response fields from the plan description.\n        String placeholder) {\n}\n",
        "serviceInterfaceTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Service behind AccountTransactionController. */\npublic interface AccountTransactionService {\n\n    AccountTransactionResponse createAccountTransaction(AccountTransactionRequest request);\n}\n",
        "backwardCompatNotes": "Legacy interface \"SOAP SubmitPayment (PAY-001)\" stays available until the cutover date agreed with its consumers; the new POST /api/v1/accounts/{id}/transactions endpoint returns the same business outcome and fields, so clients can migrate one at a time. No field is removed from the legacy response until every consumer has moved; new fields are additive only.",
        "versioningNotes": "Versioned under /api/v1. Breaking changes require a new major version (/api/v2) with a deprecation notice and a migration window for the v1 endpoint; additive changes (new optional fields, new endpoints) stay on v1. The legacy SOAP SubmitPayment (PAY-001) is unversioned and is retired, not versioned, once the cutover completes.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.598669Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 2,
        "applicationName": "Payment Engine",
        "legacyInterface": "SOAP GetPaymentStatus (PAY-002)",
        "httpMethod": "GET",
        "restPath": "/api/v1/accounts/{id}/transactions",
        "description": "Replaces the SOAP payment-status query. Response: paged list of Transaction {id, transactionRef, type, amount, status, createdAt}. Auth: JWT Bearer required.",
        "openApiSpec": "# Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\nopenapi: 3.0.3\ninfo:\n  title: ICBTC Payment Engine API (generated template)\n  version: 1.0.0\npaths:\n  /api/v1/accounts/{id}/transactions:\n    get:\n      summary: SOAP GetPaymentStatus (PAY-002)\n      operationId: getAccountTransaction\n      security:\n        - bearerAuth: []\n      responses:\n        '200':\n          description: Success\n        '400':\n          description: Validation failed\n        '401':\n          description: Unauthenticated\n        '403':\n          description: Forbidden\ncomponents:\n  securitySchemes:\n    bearerAuth:\n      type: http\n      scheme: bearer\n      bearerFormat: JWT\n",
        "controllerTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n@RestController\n@RequestMapping(\"/api/v1/accounts\")\npublic class AccountTransactionController {\n\n    private final AccountTransactionService service;\n\n    public AccountTransactionController(AccountTransactionService service) {\n        this.service = service;\n    }\n\n    @GetMapping(\"{id}/transactions\")\n    public ResponseEntity<AccountTransactionResponse> getAccountTransaction(\n            @Valid @RequestBody AccountTransactionRequest request) {\n        // TODO: delegate to AccountTransactionService and map the result.\n        return ResponseEntity.ok(service.getAccountTransaction(request));\n    }\n}\n",
        "dtoTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Request DTO for GET /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionRequest(\n        // TODO: copy the request fields from the plan description.\n        String placeholder) {\n}\n\n/** Response DTO for GET /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionResponse(\n        // TODO: copy the response fields from the plan description.\n        String placeholder) {\n}\n",
        "serviceInterfaceTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Service behind AccountTransactionController. */\npublic interface AccountTransactionService {\n\n    AccountTransactionResponse getAccountTransaction(AccountTransactionRequest request);\n}\n",
        "backwardCompatNotes": "Legacy interface \"SOAP GetPaymentStatus (PAY-002)\" stays available until the cutover date agreed with its consumers; the new GET /api/v1/accounts/{id}/transactions endpoint returns the same business outcome and fields, so clients can migrate one at a time. No field is removed from the legacy response until every consumer has moved; new fields are additive only.",
        "versioningNotes": "Versioned under /api/v1. Breaking changes require a new major version (/api/v2) with a deprecation notice and a migration window for the v1 endpoint; additive changes (new optional fields, new endpoints) stay on v1. The legacy SOAP GetPaymentStatus (PAY-002) is unversioned and is retired, not versioned, once the cutover completes.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.603543Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    },
    {
        "id": 3,
        "applicationName": "Payment Engine",
        "legacyInterface": "Batch payment file (PAY-BATCH)",
        "httpMethod": "POST",
        "restPath": "/api/v1/accounts/{id}/transactions",
        "description": "Replaces the nightly batch payment file: each file line becomes one POST with {type, amount, description}; failed lines are reported per-line instead of failing the whole file. Auth: JWT Bearer required.",
        "openApiSpec": "# Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\nopenapi: 3.0.3\ninfo:\n  title: ICBTC Payment Engine API (generated template)\n  version: 1.0.0\npaths:\n  /api/v1/accounts/{id}/transactions:\n    post:\n      summary: Batch payment file (PAY-BATCH)\n      operationId: postAccountTransaction\n      security:\n        - bearerAuth: []\n      responses:\n        '200':\n          description: Success\n        '400':\n          description: Validation failed\n        '401':\n          description: Unauthenticated\n        '403':\n          description: Forbidden\ncomponents:\n  securitySchemes:\n    bearerAuth:\n      type: http\n      scheme: bearer\n      bearerFormat: JWT\n",
        "controllerTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n@RestController\n@RequestMapping(\"/api/v1/accounts\")\npublic class AccountTransactionController {\n\n    private final AccountTransactionService service;\n\n    public AccountTransactionController(AccountTransactionService service) {\n        this.service = service;\n    }\n\n    @PostMapping(\"{id}/transactions\")\n    public ResponseEntity<AccountTransactionResponse> createAccountTransaction(\n            @Valid @RequestBody AccountTransactionRequest request) {\n        // TODO: delegate to AccountTransactionService and map the result.\n        return ResponseEntity.ok(service.createAccountTransaction(request));\n    }\n}\n",
        "dtoTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Request DTO for POST /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionRequest(\n        // TODO: copy the request fields from the plan description.\n        String placeholder) {\n}\n\n/** Response DTO for POST /api/v1/accounts/{id}/transactions. */\npublic record AccountTransactionResponse(\n        // TODO: copy the response fields from the plan description.\n        String placeholder) {\n}\n",
        "serviceInterfaceTemplate": "// Generated template — produced by the API Modernization Agent (demo/mock). Verify before use.\n/** Service behind AccountTransactionController. */\npublic interface AccountTransactionService {\n\n    AccountTransactionResponse createAccountTransaction(AccountTransactionRequest request);\n}\n",
        "backwardCompatNotes": "Legacy interface \"Batch payment file (PAY-BATCH)\" stays available until the cutover date agreed with its consumers; the new POST /api/v1/accounts/{id}/transactions endpoint returns the same business outcome and fields, so clients can migrate one at a time. No field is removed from the legacy response until every consumer has moved; new fields are additive only.",
        "versioningNotes": "Versioned under /api/v1. Breaking changes require a new major version (/api/v2) with a deprecation notice and a migration window for the v1 endpoint; additive changes (new optional fields, new endpoints) stay on v1. The legacy Batch payment file (PAY-BATCH) is unversioned and is retired, not versioned, once the cutover completes.",
        "status": "PENDING",
        "reviewedBy": null,
        "reviewedAt": null,
        "reviewReason": null,
        "createdAt": "2026-11-22T03:53:39.604566Z",
        "approvalsReceived": 0,
        "approvalsRequired": 2
    }
],
  customers: [
    {
        "id": 1,
        "customerNumber": "CUST-1001",
        "firstName": "Priya",
        "lastName": "Sharma",
        "fullName": "Priya Sharma",
        "email": "priya.sharma@example.com",
        "phone": "214-555-0101",
        "dateOfBirth": "1988-04-12",
        "address": "1200 Main St, Dallas, TX",
        "type": "INDIVIDUAL",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.801949Z"
    },
    {
        "id": 2,
        "customerNumber": "CUST-1002",
        "firstName": "Marcus",
        "lastName": "Chen",
        "fullName": "Marcus Chen",
        "email": "marcus.chen@example.com",
        "phone": "972-555-0102",
        "dateOfBirth": "1979-09-03",
        "address": "4500 Belt Line Rd, Addison, TX",
        "type": "INDIVIDUAL",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.852312Z"
    },
    {
        "id": 3,
        "customerNumber": "CUST-1003",
        "firstName": "Aisha",
        "lastName": "Patel",
        "fullName": "Aisha Patel",
        "email": "aisha.patel@example.com",
        "phone": "469-555-0103",
        "dateOfBirth": "1995-01-27",
        "address": "88 Elm St, Frisco, TX",
        "type": "INDIVIDUAL",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.854316Z"
    },
    {
        "id": 4,
        "customerNumber": "CUST-1004",
        "firstName": "Robert",
        "lastName": "Nguyen",
        "fullName": "Robert Nguyen",
        "email": "robert.nguyen@example.com",
        "phone": "214-555-0104",
        "dateOfBirth": "1972-11-19",
        "address": "2200 Oak Lawn Ave, Dallas, TX",
        "type": "INDIVIDUAL",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.889729Z"
    },
    {
        "id": 5,
        "customerNumber": "CUST-1005",
        "firstName": "Sofia",
        "lastName": "Garcia",
        "fullName": "Sofia Garcia",
        "email": "sofia.garcia@example.com",
        "phone": "817-555-0105",
        "dateOfBirth": "1991-06-08",
        "address": "15 Sundance Sq, Fort Worth, TX",
        "type": "INDIVIDUAL",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.891234Z"
    },
    {
        "id": 6,
        "customerNumber": "CUST-1006",
        "firstName": "Acme",
        "lastName": "Retail Group",
        "fullName": "Acme Retail Group",
        "email": "finance@acme-retail.example.com",
        "phone": "214-555-0106",
        "dateOfBirth": null,
        "address": "500 Commerce St, Dallas, TX",
        "type": "BUSINESS",
        "status": "ACTIVE",
        "kycStatus": "NOT_STARTED",
        "createdAt": "2026-11-22T03:52:27.892627Z"
    }
],
  accounts: [
    {
        "id": 1,
        "accountNumber": "SAV-100001",
        "customerId": 1,
        "customerName": "Priya Sharma",
        "type": "SAVINGS",
        "currency": "USD",
        "balance": 18420.55,
        "availableBalance": 18420.55,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.894082Z"
    },
    {
        "id": 2,
        "accountNumber": "CUR-100002",
        "customerId": 1,
        "customerName": "Priya Sharma",
        "type": "CURRENT",
        "currency": "USD",
        "balance": 5320.1,
        "availableBalance": 5320.1,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.897290Z"
    },
    {
        "id": 3,
        "accountNumber": "SAV-100003",
        "customerId": 2,
        "customerName": "Marcus Chen",
        "type": "SAVINGS",
        "currency": "USD",
        "balance": 42100.0,
        "availableBalance": 42100.0,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.898762Z"
    },
    {
        "id": 4,
        "accountNumber": "CUR-100004",
        "customerId": 2,
        "customerName": "Marcus Chen",
        "type": "CURRENT",
        "currency": "USD",
        "balance": 12875.4,
        "availableBalance": 12875.4,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.900076Z"
    },
    {
        "id": 5,
        "accountNumber": "SAV-100005",
        "customerId": 3,
        "customerName": "Aisha Patel",
        "type": "SAVINGS",
        "currency": "USD",
        "balance": 9640.25,
        "availableBalance": 9640.25,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.901310Z"
    },
    {
        "id": 6,
        "accountNumber": "FD-100006",
        "customerId": 3,
        "customerName": "Aisha Patel",
        "type": "FIXED_DEPOSIT",
        "currency": "USD",
        "balance": 25000.0,
        "availableBalance": 25000.0,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.902636Z"
    },
    {
        "id": 7,
        "accountNumber": "SAV-100007",
        "customerId": 4,
        "customerName": "Robert Nguyen",
        "type": "SAVINGS",
        "currency": "USD",
        "balance": 67340.8,
        "availableBalance": 67340.8,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.903956Z"
    },
    {
        "id": 8,
        "accountNumber": "CUR-100008",
        "customerId": 4,
        "customerName": "Robert Nguyen",
        "type": "CURRENT",
        "currency": "USD",
        "balance": 2910.55,
        "availableBalance": 2910.55,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.905244Z"
    },
    {
        "id": 9,
        "accountNumber": "SAV-100009",
        "customerId": 5,
        "customerName": "Sofia Garcia",
        "type": "SAVINGS",
        "currency": "USD",
        "balance": 14230.0,
        "availableBalance": 14230.0,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.906512Z"
    },
    {
        "id": 10,
        "accountNumber": "CUR-100010",
        "customerId": 6,
        "customerName": "Acme Retail Group",
        "type": "CURRENT",
        "currency": "USD",
        "balance": 184500.75,
        "availableBalance": 184500.75,
        "status": "ACTIVE",
        "openedAt": "2026-11-22T03:52:27.907735Z"
    }
],
  transactions: [
    {
        "id": 2,
        "transactionRef": "TXN-F03EEEEC",
        "accountId": 1,
        "accountNumber": "SAV-100001",
        "type": "WITHDRAWAL",
        "amount": 320.0,
        "currency": "USD",
        "description": "ATM withdrawal — Main St branch",
        "status": "COMPLETED",
        "relatedAccountNumber": null,
        "debitAccountNumber": "SAV-100001",
        "creditAccountNumber": null,
        "createdAt": "2026-11-22T03:52:27.911566Z"
    },
    {
        "id": 1,
        "transactionRef": "TXN-C9A5FADF",
        "accountId": 1,
        "accountNumber": "SAV-100001",
        "type": "DEPOSIT",
        "amount": 2500.0,
        "currency": "USD",
        "description": "Payroll deposit — Acme Retail Group",
        "status": "COMPLETED",
        "relatedAccountNumber": null,
        "debitAccountNumber": null,
        "creditAccountNumber": "SAV-100001",
        "createdAt": "2026-11-22T03:52:27.909197Z"
    },
    {
        "id": 5,
        "transactionRef": "TXN-6EF1DB0D",
        "accountId": 2,
        "accountNumber": "CUR-100002",
        "type": "TRANSFER_OUT",
        "amount": 500.0,
        "currency": "USD",
        "description": "Transfer to savings",
        "status": "COMPLETED",
        "relatedAccountNumber": "SAV-100001",
        "debitAccountNumber": "CUR-100002",
        "creditAccountNumber": "SAV-100001",
        "createdAt": "2026-11-22T03:52:27.915495Z"
    }
],
  loans: [
    {
        "id": 1,
        "loanNumber": "LOAN-1001",
        "customerId": 2,
        "customerName": "Marcus Chen",
        "accountId": 4,
        "accountNumber": "CUR-100004",
        "type": "HOME",
        "principalAmount": 385000.0,
        "interestRateAnnualPct": 6.25,
        "termMonths": 360,
        "outstandingBalance": 342180.5,
        "emi": 2370.51,
        "repaymentStatus": "CURRENT",
        "status": "ACTIVE",
        "disbursedAt": "2026-11-22T03:52:27.937433Z"
    },
    {
        "id": 2,
        "loanNumber": "LOAN-1002",
        "customerId": 3,
        "customerName": "Aisha Patel",
        "accountId": 5,
        "accountNumber": "SAV-100005",
        "type": "AUTO",
        "principalAmount": 28500.0,
        "interestRateAnnualPct": 7.1,
        "termMonths": 60,
        "outstandingBalance": 21480.0,
        "emi": 565.68,
        "repaymentStatus": "CURRENT",
        "status": "ACTIVE",
        "disbursedAt": "2026-11-22T03:52:27.940728Z"
    },
    {
        "id": 3,
        "loanNumber": "LOAN-1003",
        "customerId": 4,
        "customerName": "Robert Nguyen",
        "accountId": 7,
        "accountNumber": "SAV-100007",
        "type": "PERSONAL",
        "principalAmount": 15000.0,
        "interestRateAnnualPct": 9.75,
        "termMonths": 36,
        "outstandingBalance": 8250.0,
        "emi": 482.25,
        "repaymentStatus": "CURRENT",
        "status": "ACTIVE",
        "disbursedAt": "2026-11-22T03:52:27.989090Z"
    }
],
  audit: [
    {
        "id": 1,
        "username": "admin@abcbank.demo",
        "action": "LOGIN",
        "details": "User logged in",
        "createdAt": "2026-11-22T03:52:32.033327Z"
    },
    {
        "id": 2,
        "username": "analyst@abcbank.demo",
        "action": "LOGIN",
        "details": "User logged in",
        "createdAt": "2026-11-22T03:52:32.226053Z"
    },
    {
        "id": 3,
        "username": "compliance@abcbank.demo",
        "action": "LOGIN",
        "details": "User logged in",
        "createdAt": "2026-11-22T03:52:32.391995Z"
    },
    {
        "id": 4,
        "username": "architect@abcbank.demo",
        "action": "LOGIN",
        "details": "User logged in",
        "createdAt": "2026-11-22T03:52:32.521849Z"
    },
    {
        "id": 5,
        "username": "data@abcbank.demo",
        "action": "LOGIN",
        "details": "User logged in",
        "createdAt": "2026-11-22T03:52:32.650337Z"
    },
    {
        "id": 6,
        "username": "admin@abcbank.demo",
        "action": "KNOWLEDGE_ASK",
        "details": "Asked: What is the Savings Account interest rate?",
        "createdAt": "2026-11-22T03:52:32.827502Z"
    },
    {
        "id": 7,
        "username": "admin@abcbank.demo",
        "action": "KNOWLEDGE_ASK",
        "details": "Asked: blorp fizzle wumpus zzz",
        "createdAt": "2026-11-22T03:52:32.911991Z"
    },
    {
        "id": 8,
        "username": "admin@abcbank.demo",
        "action": "AGENT_RUN",
        "details": "Agent risk-assessment completed for Payment Engine: Risk for Payment Engine: 95/100 (HIGH)",
        "createdAt": "2026-11-22T03:52:33.034951Z"
    },
    {
        "id": 9,
        "username": "admin@abcbank.demo",
        "action": "AGENT_RUN",
        "details": "Agent readiness completed for Payment Engine: Readiness for Payment Engine: 21/100",
        "createdAt": "2026-11-22T03:52:33.245308Z"
    },
    {
        "id": 10,
        "username": "admin@abcbank.demo",
        "action": "AGENT_RUN",
        "details": "Agent testing completed for Payment Engine: Generated 18 test cases for Payment Engine (all PENDING human approval)",
        "createdAt": "2026-11-22T03:52:33.405779Z"
    },
    {
        "id": 11,
        "username": "admin@abcbank.demo",
        "action": "AGENT_RUN",
        "details": "Agent modernization-recommendation completed for Internet Banking: Recommended REPLACE for Internet Banking (effort M, confidence 0.63)",
        "createdAt": "2026-11-22T03:52:33.535761Z"
    },
    {
        "id": 12,
        "username": "admin@abcbank.demo",
        "action": "LOAN_REPAYMENT",
        "details": "Repayment of 1000 on loan ***1001; outstanding now 341180.50",
        "createdAt": "2026-11-22T03:52:34.032951Z"
    },
    {
        "id": 13,
        "username": "admin@abcbank.demo",
        "action": "AGENT_RUN",
        "details": "Agent legacy-code-analysis completed for Payment Engine: Analyzed 4 lines across 1 samples (Java); complexity 3/10",
        "createdAt": "2026-11-22T03:52:34.096500Z"
    },
    {
        "id": 14,
        "username": "architect@abcbank.demo",
        "action": "DOCUMENT_INGEST",
        "details": "Ingested document \"Coordinator arch doc\" from coord-check",
        "createdAt": "2026-11-22T03:52:34.202105Z"
    }
],
  legacyRun: {
    "id": 8,
    "agentType": "legacy-code-analysis",
    "targetType": "APPLICATION",
    "targetId": 2,
    "targetName": "Payment Engine",
    "status": "COMPLETED",
    "summary": "Analyzed 83 lines across 3 samples (COBOL, Java); complexity 9/10",
    "findings": {
        "languages": [
            "COBOL",
            "Java"
        ],
        "totalLines": 83,
        "sampleCount": 3,
        "patterns": [
            "batch-job",
            "soap-endpoint",
            "hardcoded-business-rule",
            "database-call",
            "file-io"
        ],
        "businessRules": [
            "01  TXN-FEE-RATE      PIC 9V999 VALUE 0.015.",
            "01  TRANSACTION-LIMIT PIC 9(9)V99 VALUE 10000.00.",
            "01  LATE-FEE          PIC 9(5)V99 VALUE 25.00."
        ],
        "dependencies": [
            "Core Ledger",
            "Payment Gateway",
            "PAY-GATEWAY",
            "CORE-LEDGER",
            "FRAUD-DETECTION"
        ],
        "complexityScore": 9,
        "complexityExplanation": "base 3, +1 extra language(s), +1 COBOL, +1 SOAP endpoint, +1 batch job, +1 with 3+ hardcoded rules, +1 with 3+ dependencies",
        "riskFlags": [
            "COBOL codebase — scarce maintenance skills",
            "SOAP endpoint — legacy protocol, no longer supported by new channels",
            "Business rules hardcoded in source — changes require a code release",
            "Nightly batch dependency — constrained by the batch window",
            "Very high complexity — re-architecture risk",
            "Many downstream dependencies"
        ],
        "hasSamples": true,
        "dependencyGraph": {
            "nodes": [
                {
                    "type": "application",
                    "id": "Payment Engine",
                    "label": "Payment Engine"
                },
                {
                    "type": "system",
                    "id": "Core Ledger",
                    "label": "Core Ledger"
                },
                {
                    "type": "system",
                    "id": "Payment Gateway",
                    "label": "Payment Gateway"
                },
                {
                    "type": "system",
                    "id": "PAY-GATEWAY",
                    "label": "PAY-GATEWAY"
                },
                {
                    "type": "system",
                    "id": "CORE-LEDGER",
                    "label": "CORE-LEDGER"
                },
                {
                    "type": "system",
                    "id": "FRAUD-DETECTION",
                    "label": "FRAUD-DETECTION"
                }
            ],
            "edges": [
                {
                    "from": "Payment Engine",
                    "to": "Core Ledger"
                },
                {
                    "from": "Payment Engine",
                    "to": "Payment Gateway"
                },
                {
                    "from": "Payment Engine",
                    "to": "PAY-GATEWAY"
                },
                {
                    "from": "Payment Engine",
                    "to": "CORE-LEDGER"
                },
                {
                    "from": "Payment Engine",
                    "to": "FRAUD-DETECTION"
                }
            ]
        },
        "evidence": [
            {
                "excerpt": "01  TXN-FEE-RATE      PIC 9V999 VALUE 0.015.",
                "line": "9",
                "file": "PAY-SETTLE.cbl"
            },
            {
                "excerpt": "01  TRANSACTION-LIMIT PIC 9(9)V99 VALUE 10000.00.",
                "line": "10",
                "file": "PAY-SETTLE.cbl"
            },
            {
                "excerpt": "01  LATE-FEE          PIC 9(5)V99 VALUE 25.00.",
                "line": "11",
                "file": "PAY-SETTLE.cbl"
            }
        ]
    },
    "requestedBy": "admin@abcbank.demo",
    "startedAt": "2026-11-22T03:53:39.633523523Z",
    "completedAt": "2026-11-22T03:53:39.639220645Z"
},
  reconciliation: {
    "accountsChecked": 10,
    "discrepancyCount": 10,
    "totalDiscrepancy": 374417.08,
    "discrepancies": [
        {
            "accountId": 1,
            "accountNumber": "SAV-100001",
            "balance": 18420.55,
            "transactionSum": 730.0,
            "difference": 17690.55
        },
        {
            "accountId": 2,
            "accountNumber": "CUR-100002",
            "balance": 5320.1,
            "transactionSum": 300.0,
            "difference": 5020.1
        },
        {
            "accountId": 3,
            "accountNumber": "SAV-100003",
            "balance": 42100.0,
            "transactionSum": 5086.4,
            "difference": 37013.6
        },
        {
            "accountId": 4,
            "accountNumber": "CUR-100004",
            "balance": 12875.4,
            "transactionSum": -612.75,
            "difference": 13488.15
        },
        {
            "accountId": 5,
            "accountNumber": "SAV-100005",
            "balance": 9640.25,
            "transactionSum": 200.0,
            "difference": 9440.25
        },
        {
            "accountId": 6,
            "accountNumber": "FD-100006",
            "balance": 25000.0,
            "transactionSum": 104.17,
            "difference": 24895.83
        },
        {
            "accountId": 7,
            "accountNumber": "SAV-100007",
            "balance": 67340.8,
            "transactionSum": 1310.0,
            "difference": 66030.8
        },
        {
            "accountId": 8,
            "accountNumber": "CUR-100008",
            "balance": 2910.55,
            "transactionSum": -96.5,
            "difference": 3007.05
        },
        {
            "accountId": 9,
            "accountNumber": "SAV-100009",
            "balance": 14230.0,
            "transactionSum": 1600.0,
            "difference": 12630.0
        },
        {
            "accountId": 10,
            "accountNumber": "CUR-100010",
            "balance": 184500.75,
            "transactionSum": -700.0,
            "difference": 185200.75
        }
    ],
    "note": "Difference is balance minus the signed sum of COMPLETED transactions. Seeded balances are as-of balances and opening balances are not in the transaction log, so those accounts show their opening balance as the difference; accounts posted entirely through the API from zero reconcile to zero."
},
}))

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getApplications: async () =>
      fixtures.applications.map((a, i) => actual.normalizeApplication(a, i)),
    getSystemInfo: async () => ({
      provider: 'mock',
      model: 'icbtc-mock-llm-1',
      version: '0.1.0-SNAPSHOT',
    }),
    listRisks: async () => [actual.normalizeRiskAssessment(fixtures.risk)],
    listRiskItems: async () => fixtures.riskItems.map((r) => actual.normalizeRiskItem(r)),
    listReadiness: async () => [actual.normalizeReadinessAssessment(fixtures.readiness)],
    listTestCases: async () => fixtures.testCases.map((t) => actual.normalizeTestCase(t)),
    listRecommendations: async () =>
      fixtures.recommendations.map((r) => actual.normalizeRecommendation(r)),
    listMigrationMappings: async () =>
      fixtures.mappings.map((m) => actual.normalizeMigrationMapping(m)),
    requestMappingClarification: async (id: number) => {
      const found = fixtures.mappings.find((m) => m.id === id)
      return actual.normalizeMigrationMapping({ ...found, status: 'NEEDS_CLARIFICATION' })
    },
    approveMigrationMapping: async (id: number) => {
      const found = fixtures.mappings.find((m) => m.id === id)
      return actual.normalizeMigrationMapping({ ...found, status: 'APPROVED' })
    },
    listApiPlans: async () => fixtures.apiPlans.map((p) => actual.normalizeApiPlan(p)),
    getCustomers: async () => fixtures.customers.map((c) => actual.normalizeCustomer(c)),
    // Live banking summary for the seeded data (
    // totalTransactions is the seeded count — no live capture was supplied).
    getBankingSummary: async () => ({
      totalCustomers: 6,
      totalAccounts: 10,
      totalActiveBalances: 382338.4,
      totalLoans: 3,
      totalActiveLoanOutstanding: 371910.5,
      totalTransactions: 20,
    }),
    getAccounts: async () => fixtures.accounts.map((a) => actual.normalizeAccount(a)),
    getAccountTransactions: async () =>
      fixtures.transactions.map((t) => actual.normalizeTransaction(t)),
    getLoans: async () => fixtures.loans.map((l) => actual.normalizeLoan(l)),
    // Live reconciliation shape: no `balanced` /
    // totalDebits / totalCredits fields — accountsChecked,
    // discrepancyCount, totalDiscrepancy and object discrepancies.
    getReconciliation: async () => fixtures.reconciliation,
    updateCustomerKyc: async (id: number, status: string) => {
      const found = fixtures.customers.find((c) => c.id === id)
      return actual.normalizeCustomer({ ...found, kycStatus: status })
    },
    repayLoan: async (id: number, amount: number) => {
      const found = fixtures.loans.find((l) => l.id === id)
      return actual.normalizeLoan({
        ...found,
        outstandingBalance: (found?.outstandingBalance ?? 0) - amount,
      })
    },
    applyInterest: async (id: number, payload: { annualRatePct: number; days: number }) => {
      const found = fixtures.accounts.find((a) => a.id === id)
      const interest = ((found?.balance ?? 0) * payload.annualRatePct * payload.days) / 36500
      return actual.normalizeAccount({
        ...found,
        balance: (found?.balance ?? 0) + interest,
        availableBalance: (found?.availableBalance ?? 0) + interest,
      })
    },
    listAuditEvents: async () => fixtures.audit.map((e) => actual.normalizeAuditEvent(e)),
    runLegacyAnalysis: async () => actual.normalizeAgentRun(fixtures.legacyRun),
    runRiskAssessment: async () => actual.normalizeAgentRun({
      id: 9, agentType: 'RISK_ASSESSMENT', targetName: 'Payment Engine', status: 'COMPLETED',
      summary: 'ok', findings: { score: 95, level: 'HIGH' },
      requestedBy: 'admin@abcbank.demo', startedAt: '2026-11-21T10:00:00Z', completedAt: '2026-11-21T10:01:00Z',
    }),
  }
})

function renderPage(page: React.ReactNode) {
  return render(<MemoryRouter>{page}</MemoryRouter>)
}

describe('Risks page — per-risk records', () => {
  it('renders all 10 fields with CRITICAL severity and status chips', async () => {
    renderPage(<Risks />)
    expect(await screen.findByText('RSK-001', {}, { timeout: 5000 })).toBeInTheDocument()
    // Live RSK-001: the points live inside the
    // description / business-impact text — there is no points/title field.
    expect(screen.getByText('Inventory risk level HIGH (30 risk points)')).toBeInTheDocument()
    expect(screen.getAllByText('CRITICAL').length).toBe(2)
    expect(screen.getByText(/Contributes 30 of the 95\/100 risk score/)).toBeInTheDocument()
    expect(screen.getByText(/scored 30 points for Payment Engine/)).toBeInTheDocument()
    // RSK-001 and RSK-006 share this mitigation sentence.
    expect(screen.getAllByText(/record a mitigation plan before the next modernization milestone/).length).toBe(2)
    // Live owners are roles, not emails.
    expect(screen.getAllByText('PROJECT_MANAGER').length).toBe(3)
    expect(screen.getAllByText('SOLUTION_ARCHITECT').length).toBe(3)
    expect(screen.getByText('RSK-002')).toBeInTheDocument()
    expect(screen.getByText('RSK-006')).toBeInTheDocument()
    expect(screen.getByText('6 of 6 risks')).toBeInTheDocument()
    // Aggregate assessment still renders.
    expect(screen.getByText('Score 95')).toBeInTheDocument()
    expect(screen.getByText('Inventory risk level HIGH')).toBeInTheDocument()
    expect(screen.getByText('Legacy complexity 9/10')).toBeInTheDocument()
  })

  it('filters the table by severity', async () => {
    renderPage(<Risks />)
    expect(await screen.findByText('RSK-001', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.mouseDown(screen.getByLabelText('Severity'))
    fireEvent.click(screen.getByRole('option', { name: 'CRITICAL' }))
    expect(screen.queryByText('RSK-003')).not.toBeInTheDocument()
    expect(screen.queryByText('RSK-005')).not.toBeInTheDocument()
    expect(screen.getByText('RSK-001')).toBeInTheDocument()
    expect(screen.getByText('RSK-002')).toBeInTheDocument()
  })
})

describe('Readiness page — 13-item checklist', () => {
  it('renders the checklist, open risks, approvals, next actions and the disclaimer', async () => {
    renderPage(<Readiness />)
    expect(await screen.findByText('Payment Engine', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('Readiness 21/100')).toBeInTheDocument()
    // Live: only 1 of 13 checks completed, 1 failed (open critical risks).
    expect(screen.getByText('Readiness checklist (1 of 13 completed)')).toBeInTheDocument()
    expect(screen.getByText('open critical risks')).toBeInTheDocument()
    expect(screen.getByText('2 open critical risk(s)')).toBeInTheDocument()
    expect(screen.getByText('application analysis completion')).toBeInTheDocument()
    expect(screen.getByText('RSK-001: Inventory risk level HIGH (30 risk points)')).toBeInTheDocument()
    // Live required approvals are the 18 unapproved test-case names.
    expect(screen.getByText('Deposit increases the account balance')).toBeInTheDocument()
    expect(screen.getByText('Resolve open critical risks: 2 open critical risk(s)')).toBeInTheDocument()
    expect(screen.getByText('NO-GO — 1 of 13 readiness checks failed: open critical risks')).toBeInTheDocument()
    expect(screen.getByText('A go-live recommendation is never production authorization.')).toBeInTheDocument()
    // Dimensions still render.
    expect(screen.getByText('Code analysability')).toBeInTheDocument()
  })
})

describe('Testing page — templates and traceability', () => {
  it('renders JUnit/API/SQL templates with downloads and tolerates null requirement refs', async () => {
    renderPage(<TestCases />)
    expect(await screen.findByText('Overdraft withdrawal is rejected and the balance is unchanged', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('18 of 18 test cases')).toBeInTheDocument()
    // Live: 8 of 18 cases have requirementRef null. Isolate case 3
    // (BOUNDARY, null ref) via search — it is the only case whose
    // searchable text contains "balance is unchanged".
    fireEvent.change(screen.getByLabelText('Search test cases'), { target: { value: 'balance is unchanged' } })
    fireEvent.click(screen.getByRole('button', { name: /Overdraft withdrawal is rejected/ }))
    // "Coverage:" is a <strong> element, so the line's text is split
    // across nodes — match on the whole element's textContent.
    expect(screen.getByText((_c, el) => el?.textContent === 'Coverage: Covers the boundary behaviour: Overdraft withdrawal is rejected and the balance is unchanged.')).toBeInTheDocument()
    // No Requirement line at all for a null requirementRef.
    expect(screen.queryByText((_c, el) => el?.textContent?.startsWith('Requirement:') ?? false)).not.toBeInTheDocument()
    expect(screen.getByText(/testOverdraftWithdrawalRejectedBalanceUnchanged/)).toBeInTheDocument()
    expect(screen.getByText(/SELECT balance FROM accounts WHERE id = 1; -- expect unchanged/)).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Download' }).length).toBeGreaterThan(0)
    // Case 9 carries the live requirement ref OVERDRAFT-001.
    fireEvent.change(screen.getByLabelText('Search test cases'), { target: { value: '' } })
    fireEvent.change(screen.getByLabelText('Search test cases'), { target: { value: 'within the available balance' } })
    fireEvent.click(screen.getByRole('button', { name: /Overdraft: withdrawal within the available balance/ }))
    expect(screen.getByText((_c, el) => el?.textContent === 'Requirement: OVERDRAFT-001')).toBeInTheDocument()
    expect(screen.getByText(/testOverdraftSufficientFundsWithdraws/)).toBeInTheDocument()
    // All 10 live categories render.
    fireEvent.change(screen.getByLabelText('Search test cases'), { target: { value: '' } })
    expect(screen.getAllByText('NEGATIVE').length).toBe(2)
    expect(screen.getAllByText('SECURITY').length).toBe(3)
    expect(screen.getByText('FUNCTIONAL')).toBeInTheDocument()
    expect(screen.getByText('API')).toBeInTheDocument()
  })

  it('filters by search text', async () => {
    renderPage(<TestCases />)
    expect(await screen.findByText('Deposit increases the account balance', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Search test cases'), { target: { value: 'overdraft' } })
    expect(screen.queryByText('Deposit increases the account balance')).not.toBeInTheDocument()
    expect(screen.getByText('Overdraft withdrawal is rejected and the balance is unchanged')).toBeInTheDocument()
  })
})

describe('Recommendations page — depth', () => {
  it('renders the live REPLACE with benefits/risks/dependencies and the disclaimer', async () => {
    renderPage(<Recommendations />)
    // Live: a single recommendation, for Internet Banking (not Payment
    // Engine), REPLACE, effort "M", confidence 0.63.
    expect(await screen.findByText('Internet Banking', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('REPLACE')).toBeInTheDocument()
    expect(screen.getByText('Effort: M')).toBeInTheDocument()
    expect(screen.getByText('Confidence 63%')).toBeInTheDocument()
    expect(screen.getByText('0 of 1 approvals')).toBeInTheDocument()
    expect(screen.getByText(/Work has not started and there is no reusable code/)).toBeInTheDocument()
    expect(screen.getByText('Modern off-the-shelf capability with vendor support')).toBeInTheDocument()
    expect(screen.getByText('Vendor lock-in and licensing cost')).toBeInTheDocument()
    expect(screen.getByText('An approved data-migration mapping for the legacy data')).toBeInTheDocument()
    expect(screen.getByText('AI-generated estimate — not a validated project commitment.')).toBeInTheDocument()
    // Evidence is the flattened findings object.
    expect(screen.getByText('Complexity: 4/10')).toBeInTheDocument()
    expect(screen.getByText('Current strategy: REFACTOR')).toBeInTheDocument()
  })
})

describe('Migration page — depth', () => {
  it('renders types, AI explanation, validation status and the live AI_SUGGESTED rows', async () => {
    renderPage(<MigrationMappings />)
    expect(await screen.findByText(/TXN_ID → Transaction\.id/, {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('6 of 6 mappings')).toBeInTheDocument()
    // CHAR(20) is the source type of both TXN_ID and ACCT_NO.
    expect(screen.getAllByText('Source type: CHAR(20)').length).toBe(2)
    expect(screen.getByText('Target type: BIGINT')).toBeInTheDocument()
    // The aiExplanation repeats the transformation text.
    expect(screen.getAllByText(/legacy transaction id becomes the transaction reference/).length).toBe(2)
    // Live: all 6 mappings are AI_SUGGESTED with validation UNVALIDATED.
    expect(screen.getAllByText(/Validation: UNVALIDATED/).length).toBe(6)
    expect(screen.getAllByText('AWAITING REVIEW').length).toBe(6)
    expect(screen.getByText(/TXN_AMT → Transaction\.amount/)).toBeInTheDocument()
    expect(screen.getByText('Source type: INTEGER (cents)')).toBeInTheDocument()
  })

  it('request clarification moves an AI_SUGGESTED mapping to NEEDS_CLARIFICATION', async () => {
    renderPage(<MigrationMappings />)
    expect(await screen.findByText(/TXN_ID → Transaction\.id/, {}, { timeout: 5000 })).toBeInTheDocument()
    // The clarification button lives inside the collapsed accordion —
    // expand it first (role queries skip hidden content).
    fireEvent.click(screen.getByRole('button', { name: /TXN_ID → Transaction\.id/ }))
    fireEvent.click(await screen.findByRole('button', { name: 'Request Clarification' }))
    fireEvent.change(screen.getByLabelText('What needs clarification?'), {
      target: { value: 'Is TXN_ID zero-padded?' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Confirm request' }))
    expect(await screen.findByText(/Clarification requested for TXN_ID → Transaction\.id/, {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('NEEDS CLARIFICATION')).toBeInTheDocument()
  })
})

describe('API Plans page — depth', () => {
  it('renders the OpenAPI spec, templates and compat/versioning notes', async () => {
    renderPage(<ApiPlans />)
    expect(await screen.findByText((_c, el) => el?.textContent === 'Legacy interface: SOAP SubmitPayment (PAY-001)', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('3 of 3 plans')).toBeInTheDocument()
    expect(screen.getAllByText('OpenAPI specification').length).toBe(3)
    // Live specs start "openapi: 3.0.3" (not 3.0.0) and the templates
    // are multi-line generated code — match on their signatures.
    expect(screen.getAllByText(/openapi: 3\.0\.3/).length).toBe(3)
    expect(screen.getAllByText(/@RestController/).length).toBe(3)
    expect(screen.getAllByText(/public record AccountTransactionRequest/).length).toBe(3)
    expect(screen.getAllByText(/public interface AccountTransactionService/).length).toBe(3)
    expect(screen.getAllByText(/stays available until the cutover date/).length).toBe(3)
    expect(screen.getAllByText(/Versioned under \/api\/v1/).length).toBe(3)
    expect(screen.getByText((_c, el) => el?.textContent === 'Legacy interface: SOAP GetPaymentStatus (PAY-002)')).toBeInTheDocument()
    expect(screen.getByText((_c, el) => el?.textContent === 'Legacy interface: Batch payment file (PAY-BATCH)')).toBeInTheDocument()
  })
})

describe('Domain pages — depth', () => {
  it('customers show KYC status and the Set KYC action updates it', async () => {
    renderPage(<Customers />)
    expect(await screen.findByText('Priya Sharma', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('CUST-1001')).toBeInTheDocument()
    // Live KYC enum: NOT_STARTED / IN_PROGRESS / VERIFIED / FAILED —
    // there is no PENDING and no REJECTED. All 6 live customers are
    // NOT_STARTED.
    expect(screen.getAllByText('NOT STARTED').length).toBe(6)
    expect(screen.getByText('Marcus Chen')).toBeInTheDocument()
    fireEvent.click(screen.getAllByRole('button', { name: 'Set KYC' })[1])
    fireEvent.mouseDown(screen.getByLabelText('KYC status'))
    fireEvent.click(await screen.findByText('IN PROGRESS', {}, { timeout: 5000 }))
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText(/KYC status for Marcus Chen set to IN PROGRESS/, {}, { timeout: 5000 })).toBeInTheDocument()
  })

  it('accounts show ledger vs available balance, transactions with debit/credit, and reconciliation', async () => {
    renderPage(<Accounts />)
    expect(await screen.findByText('SAV-100001', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('Total balances USD 382,338.40')).toBeInTheDocument()
    // Live: ledger and available balance are equal for SAV-100001.
    expect(screen.getAllByText('USD 18,420.55').length).toBe(2)
    fireEvent.click(screen.getAllByRole('button', { name: 'Transactions' })[0])
    expect(await screen.findByText('TXN-C9A5FADF', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('TXN-6EF1DB0D')).toBeInTheDocument()
    const txTable = screen.getByRole('table', { name: 'Account transactions' })
    expect(within(txTable).getByText('CUR-100002')).toBeInTheDocument()
    expect(within(txTable).getAllByText('SAV-100001').length).toBeGreaterThan(0)
    fireEvent.click(screen.getByRole('button', { name: 'Run reconciliation' }))
    // Live reconciliation shape: no `balanced` flag — counts plus
    // object discrepancy rows.
    expect(await screen.findByText('Reconciliation', {}, { timeout: 5000 })).toBeInTheDocument()
    const detailsTable = screen.getByRole('table', { name: 'Reconciliation details' })
    expect(within(detailsTable).getByText('accountsChecked')).toBeInTheDocument()
    expect(within(detailsTable).getByText('discrepancyCount')).toBeInTheDocument()
    expect(within(detailsTable).getByText('374417.08')).toBeInTheDocument()
    expect(within(detailsTable).getByText(/opening balance/)).toBeInTheDocument()
    const discTable = screen.getByRole('table', { name: 'Reconciliation discrepancies' })
    expect(within(discTable).getByText('SAV-100001')).toBeInTheDocument()
    expect(within(discTable).getByText('17,690.55')).toBeInTheDocument()
  })

  it('loans show EMI and repayment status and the Repay action records a repayment', async () => {
    renderPage(<Loans />)
    expect(await screen.findByText('LOAN-1001', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('USD 2,370.51')).toBeInTheDocument()
    expect(screen.getByText('USD 565.68')).toBeInTheDocument()
    expect(screen.getAllByText('CURRENT').length).toBe(3)
    fireEvent.click(screen.getAllByRole('button', { name: 'Repay' })[0])
    fireEvent.change(screen.getByLabelText('Amount (USD)'), { target: { value: '1000' } })
    fireEvent.click(screen.getAllByRole('button', { name: 'Repay' })[0])
    expect(await screen.findByText(/Repayment of USD 1,000.00 recorded for LOAN-1001/, {}, { timeout: 5000 })).toBeInTheDocument()
    // Live capture of this exact flow: outstanding 342180.50 − 1000.
    expect(screen.getByText('USD 341,180.50')).toBeInTheDocument()
  })
})

describe('Audit History page', () => {
  it('renders real audit events and filters by search and date', async () => {
    renderPage(<AuditHistory />)
    // Live: 14 events, all on one day; 5 AGENT_RUN, 5 LOGIN.
    expect((await screen.findAllByText('admin@abcbank.demo', {}, { timeout: 5000 })).length).toBeGreaterThan(0)
    expect(screen.getAllByText('AGENT_RUN').length).toBe(5)
    expect(screen.getAllByText('LOGIN').length).toBe(5)
    expect(screen.getByText('14 of 14 events')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Search audit events'), { target: { value: 'analyst' } })
    expect(screen.queryByText('AGENT_RUN')).not.toBeInTheDocument()
    expect(screen.getByText('analyst@abcbank.demo')).toBeInTheDocument()
    expect(screen.getAllByText('LOGIN').length).toBe(1)
    fireEvent.change(screen.getByLabelText('Search audit events'), { target: { value: '' } })
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2026-11-22' } })
    expect(screen.getAllByText('AGENT_RUN').length).toBe(5)
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2026-11-21' } })
    expect(screen.queryByText('AGENT_RUN')).not.toBeInTheDocument()
    expect(screen.getByText('No audit events match the current filters.')).toBeInTheDocument()
  })
})

describe('Administration page', () => {
  it('renders live system info, demo users and the role matrix', async () => {
    renderPage(<Administration />)
    expect(await screen.findByText('Provider: mock', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('Model: icbtc-mock-llm-1')).toBeInTheDocument()
    expect(screen.getByText('Version: 0.1.0-SNAPSHOT')).toBeInTheDocument()
    expect(screen.getByText('admin@abcbank.demo')).toBeInTheDocument()
    expect(screen.getByText('compliance@abcbank.demo')).toBeInTheDocument()
    expect(screen.getByText('Approve / reject recommendations, mappings, API plans, test cases')).toBeInTheDocument()
    expect(screen.getByText('ADMINISTRATOR, SOLUTION_ARCHITECT, PROJECT_MANAGER')).toBeInTheDocument()
    expect(screen.getByText('View audit history')).toBeInTheDocument()
  })
})

describe('Legacy Analysis — dependency graph and evidence', () => {
  it('renders the graph nodes/edges and file/line evidence', async () => {
    renderPage(<LegacyAnalysis />)
    expect(await screen.findByText('Payment Engine — Payments (IN MODERNIZATION)', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Run analysis' }))
    expect(await screen.findByText('Dependency graph', {}, { timeout: 5000 })).toBeInTheDocument()
    // Live seeded run: 6 graph nodes / 5 edges, 5 patterns, 3 evidence
    // entries, languages COBOL + Java, 83 lines, complexity 9/10.
    expect(screen.getByText('Analyzed 83 lines across 3 samples (COBOL, Java); complexity 9/10')).toBeInTheDocument()
    expect(screen.getByText('Languages: COBOL, Java')).toBeInTheDocument()
    expect(screen.getByText('Lines: 83')).toBeInTheDocument()
    expect(screen.getByText('Complexity: 9/10')).toBeInTheDocument()
    expect(screen.getByText('batch-job')).toBeInTheDocument()
    expect(screen.getByText('soap-endpoint')).toBeInTheDocument()
    expect(screen.getByText('Payment Engine (application)')).toBeInTheDocument()
    expect(screen.getByText('Core Ledger (system)')).toBeInTheDocument()
    expect(screen.getByText('Payment Engine → Core Ledger')).toBeInTheDocument()
    // The wire sends evidence `line` as a JSON string ("9"); the
    // normaliser parses numeric strings, so the page renders the real
    // line numbers.
    expect(screen.getByText('PAY-SETTLE.cbl:9')).toBeInTheDocument()
    expect(screen.getByText('PAY-SETTLE.cbl:10')).toBeInTheDocument()
    expect(screen.getByText('PAY-SETTLE.cbl:11')).toBeInTheDocument()
    // All 3 evidence rows share the file; the first excerpt is also
    // business rule #1, so it appears twice. (Testing Library
    // normalizes the COBOL column whitespace, so match single-spaced.)
    expect(screen.getAllByText(/PAY-SETTLE\.cbl/).length).toBe(3)
    expect(screen.getAllByText(/01 TXN-FEE-RATE PIC 9V999 VALUE 0\.015\./).length).toBe(2)
  })
})

describe('Applications search', () => {
  it('filters the inventory by search text', async () => {
    renderPage(<Applications />)
    expect(await screen.findByText('Payment Engine', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Search applications'), { target: { value: 'savings' } })
    expect(screen.queryByText('Payment Engine')).not.toBeInTheDocument()
    expect(screen.getByText('Savings Account')).toBeInTheDocument()
  })
})
