import { describe, expect, it } from 'vitest'
import {
  actionErrorMessage,
  normalizeAgentRun,
  normalizeApiPlan,
  normalizeFieldMapping,
  normalizeMigrationMapping,
  normalizeReadinessAssessment,
  normalizeRiskAssessment,
  normalizeTestCase,
} from './api'

/**
 * Contract test: pins the five new agents' API response shapes
 * to payloads captured from a REAL jar run (fresh backend,
 * admin login, agents run for Payment Engine / Savings Account).
 *
 * Live shapes that the old tests got wrong (and that blanked the pages):
 * - data-migration run findings are {mappingIds, mappingCount} — there is
 *   NO `mappings` array in the findings (the list endpoint returns those);
 * - risk run findings are {assessmentId, score, level} — factors and
 *   mitigations live on the RiskAssessment, not the run;
 * - readiness run findings are {assessments: [{assessmentId,
 *   applicationName, score}], assessmentCount} — no dimensions on the run;
 * - RiskAssessment.factors is an array of OBJECTS {factor, points};
 * - ReadinessAssessment.dimensions uses codeAnalysability / riskInverted /
 *   dataMigration / testReadiness / recommendationDecided (+ weights);
 * - TestCase.steps is a single numbered STRING, not an array.
 * If the backend renames a field, this test fails instead of the pages
 * rendering blank results.
 */
describe('agents contract', () => {
  it('maps a data-migration run with mappingIds/mappingCount findings', () => {
    const run = normalizeAgentRun({
      id: 3,
      agentType: 'data-migration',
      targetType: 'APPLICATION',
      targetId: 1,
      targetName: 'Savings Account',
      status: 'COMPLETED',
      summary: 'Proposed 6 field mappings for Savings Account (all PENDING human approval)',
      findings: { mappingIds: [1, 2, 3, 4, 5, 6], mappingCount: 6 },
      requestedBy: 'admin@abcbank.demo',
      startedAt: '2026-11-22T02:13:10.548222165Z',
      completedAt: '2026-11-22T02:13:10.599428032Z',
    })

    expect(run.id).toBe(3)
    expect(run.agentType).toBe('data-migration')
    expect(run.targetName).toBe('Savings Account')
    expect(run.status).toBe('COMPLETED')
    expect(run.findingsJson.mappingCount).toBe(6)
    expect(run.findingsJson.mappingIds).toEqual([1, 2, 3, 4, 5, 6])
    // The findings carry no `mappings` array — the page must read
    // mappingCount, not findings.mappings (which was always 0).
    expect(run.findingsJson.mappings).toBeUndefined()
  })

  it('maps a data-migration run with findings as a JSON string', () => {
    const run = normalizeAgentRun({
      id: 3,
      agentType: 'data-migration',
      targetName: 'Savings Account',
      status: 'COMPLETED',
      summary: 'Proposed 6 field mappings for Savings Account (all PENDING human approval)',
      findings: JSON.stringify({ mappingIds: [1, 2, 3, 4, 5, 6], mappingCount: 6 }),
      requestedBy: 'admin@abcbank.demo',
    })

    expect(run.findingsJson.mappingIds).toEqual([1, 2, 3, 4, 5, 6])
    expect(run.findingsJson.mappingCount).toBe(6)
  })

  it('maps api-modernization and testing runs by their id lists and counts', () => {
    const apiRun = normalizeAgentRun({
      id: 4,
      agentType: 'api-modernization',
      targetType: 'APPLICATION',
      targetId: 2,
      targetName: 'Payment Engine',
      status: 'COMPLETED',
      summary: 'Designed 3 REST endpoints for Payment Engine (all PENDING human approval)',
      findings: { planIds: [1, 2, 3], planCount: 3 },
      requestedBy: 'admin@abcbank.demo',
      startedAt: '2026-11-22T02:13:10.616191156Z',
      completedAt: '2026-11-22T02:13:10.623739113Z',
    })
    expect(apiRun.findingsJson.planIds).toEqual([1, 2, 3])
    expect(apiRun.findingsJson.planCount).toBe(3)

    const testRun = normalizeAgentRun({
      id: 5,
      agentType: 'testing',
      targetType: 'APPLICATION',
      targetId: 2,
      targetName: 'Payment Engine',
      status: 'COMPLETED',
      summary: 'Generated 8 test cases for Payment Engine (all PENDING human approval)',
      findings: { testCaseIds: [1, 2, 3, 4, 5, 6, 7, 8], testCaseCount: 8 },
      requestedBy: 'admin@abcbank.demo',
      startedAt: '2026-11-22T02:13:10.642284599Z',
      completedAt: '2026-11-22T02:13:10.704059212Z',
    })
    expect(testRun.findingsJson.testCaseIds).toEqual([1, 2, 3, 4, 5, 6, 7, 8])
    expect(testRun.findingsJson.testCaseCount).toBe(8)
  })

  it('maps a risk run with score and level only (factors live on the assessment)', () => {
    const run = normalizeAgentRun({
      id: 6,
      agentType: 'risk-assessment',
      targetType: 'APPLICATION',
      targetId: 2,
      targetName: 'Payment Engine',
      status: 'COMPLETED',
      summary: 'Risk for Payment Engine: 95/100 (HIGH)',
      findings: { assessmentId: 1, score: 95, level: 'HIGH' },
      requestedBy: 'admin@abcbank.demo',
      startedAt: '2026-11-22T02:13:10.719871120Z',
      completedAt: '2026-11-22T02:13:10.732033436Z',
    })

    expect(run.findingsJson.score).toBe(95)
    expect(run.findingsJson.level).toBe('HIGH')
    expect(run.findingsJson.assessmentId).toBe(1)
    expect(run.findingsJson.factors).toBeUndefined()
  })

  it('maps a readiness run with per-application assessments', () => {
    const run = normalizeAgentRun({
      id: 7,
      agentType: 'readiness',
      targetType: 'APPLICATION',
      targetId: 2,
      targetName: 'Payment Engine',
      status: 'COMPLETED',
      summary: 'Readiness for Payment Engine: 14/100',
      findings: {
        assessments: [{ assessmentId: 1, applicationName: 'Payment Engine', score: 14 }],
        assessmentCount: 1,
      },
      requestedBy: 'admin@abcbank.demo',
      startedAt: '2026-11-22T02:13:10.794231444Z',
      completedAt: '2026-11-22T02:13:10.831240404Z',
    })

    const assessments = run.findingsJson.assessments as unknown[]
    expect(assessments).toHaveLength(1)
    const first = assessments[0] as Record<string, unknown>
    expect(first.applicationName).toBe('Payment Engine')
    expect(first.score).toBe(14)
    expect(run.findingsJson.assessmentCount).toBe(1)
  })

  it('maps a migration mapping to the UI model', () => {
    const result = normalizeMigrationMapping({
      id: 1,
      applicationName: 'Savings Account',
      sourceField: 'CUST_ID',
      targetEntity: 'Customer',
      targetField: 'id',
      transformation: 'LOOKUP: resolve the customer by legacy id before linking the account',
      confidence: 0.8,
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      reviewReason: null,
      createdAt: '2026-11-22T02:13:10.550020Z',
      approvalsReceived: 0,
      approvalsRequired: 1,
    })

    expect(result.id).toBe(1)
    expect(result.applicationName).toBe('Savings Account')
    expect(result.sourceField).toBe('CUST_ID')
    expect(result.targetEntity).toBe('Customer')
    expect(result.targetField).toBe('id')
    expect(result.transformation).toContain('LOOKUP')
    expect(result.confidence).toBe(0.8)
    expect(result.status).toBe('PENDING')
    expect(result.reviewedBy).toBeNull()
    expect(result.approvalsRequired).toBe(1)
  })

  it('maps a field mapping from a live mapping item', () => {
    const result = normalizeFieldMapping({
      sourceField: 'CUST_ID',
      targetEntity: 'Customer',
      targetField: 'id',
      transformation: 'LOOKUP: resolve the customer by legacy id before linking the account',
      confidence: 0.8,
    })
    expect(result.sourceField).toBe('CUST_ID')
    expect(result.targetField).toBe('id')
    expect(result.confidence).toBe(0.8)
  })

  it('maps an API plan to the UI model', () => {
    const result = normalizeApiPlan({
      id: 1,
      applicationName: 'Payment Engine',
      legacyInterface: 'SOAP SubmitPayment (PAY-001)',
      httpMethod: 'POST',
      restPath: '/api/v1/accounts/{id}/transactions',
      description:
        'Replaces the SOAP payment submission. Request: {type: DEPOSIT|WITHDRAWAL|TRANSFER_OUT|PAYMENT, amount, description}. Response: Transaction {id, transactionRef, accountId, type, amount, status}. Auth: JWT Bearer <redacted>; overdrafts are rejected with 400.',
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      reviewReason: null,
      createdAt: '2026-11-22T02:13:10.618285Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    })

    expect(result.id).toBe(1)
    expect(result.legacyInterface).toBe('SOAP SubmitPayment (PAY-001)')
    expect(result.httpMethod).toBe('POST')
    expect(result.restPath).toBe('/api/v1/accounts/{id}/transactions')
    expect(result.description).toContain('Replaces the SOAP payment submission')
    expect(result.status).toBe('PENDING')
    expect(result.reviewedBy).toBeNull()
    expect(result.approvalsRequired).toBe(2)
  })

  it('maps a test case whose steps arrive as one numbered string', () => {
    const result = normalizeTestCase({
      id: 3,
      applicationName: 'Payment Engine',
      name: 'Overdraft withdrawal is rejected and the balance is unchanged',
      category: 'BOUNDARY',
      steps:
        '1. Log in as admin. 2. Note the balance of account 1. 3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 999999}. 4. GET /api/v1/accounts/1.',
      expectedResult: 'The withdrawal returns 400 with an insufficient-funds error; the balance is unchanged.',
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      reviewReason: null,
      createdAt: '2026-11-22T02:13:10.694131Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    })

    expect(result.id).toBe(3)
    expect(result.name).toContain('Overdraft withdrawal is rejected')
    expect(result.category).toBe('BOUNDARY')
    // The string is split into four clean steps — no double numbering
    // ("1. 1. Log in…") and no single blob.
    expect(result.steps).toHaveLength(4)
    expect(result.steps[0]).toBe('Log in as admin.')
    expect(result.steps[1]).toBe('Note the balance of account 1.')
    expect(result.steps[2]).toContain('POST /api/v1/accounts/1/transactions')
    expect(result.steps[3]).toBe('GET /api/v1/accounts/1.')
    expect(result.steps.join(' ')).not.toContain('1. 1.')
    expect(result.expectedResult).toContain('400')
    expect(result.status).toBe('PENDING')
  })

  it('maps a risk assessment whose factors are {factor, points} objects', () => {
    const result = normalizeRiskAssessment({
      id: 1,
      applicationName: 'Payment Engine',
      score: 95,
      level: 'HIGH',
      factors: [
        { factor: 'Inventory risk level HIGH', points: 30 },
        { factor: 'Legacy complexity 9/10', points: 27 },
        { factor: 'COBOL codebase', points: 10 },
        { factor: 'SOAP endpoint', points: 8 },
        { factor: '3 hardcoded business rule(s)', points: 15 },
        { factor: 'Share of 5 open critical defects', points: 5 },
      ],
      mitigations: [
        'Plan the COBOL exit: approve the modernization recommendation before the next release.',
        'Replace the SOAP endpoint with the REST design from the approved API plan.',
        'Extract the hardcoded business rules into configuration so changes do not need a code release.',
        'Split the re-architecture into small, independently testable steps.',
      ],
      assessedBy: 'admin@abcbank.demo',
      assessedAt: '2026-11-22T02:13:10.733Z',
    })

    expect(result.id).toBe(1)
    expect(result.score).toBe(95)
    expect(result.level).toBe('HIGH')
    expect(result.factors).toHaveLength(6)
    expect(result.factors[0]).toEqual({ factor: 'Inventory risk level HIGH', points: 30 })
    expect(result.factors[1].points).toBe(27)
    expect(result.mitigations).toHaveLength(4)
    expect(result.assessedBy).toBe('admin@abcbank.demo')
  })

  it('maps a readiness assessment with its live dimension keys', () => {
    const result = normalizeReadinessAssessment({
      id: 1,
      applicationName: 'Payment Engine',
      score: 14,
      dimensions: {
        codeAnalysability: 10,
        riskInverted: 5,
        dataMigration: 50,
        testReadiness: 0,
        recommendationDecided: 0,
        weights: {
          codeAnalysability: 0.25,
          riskInverted: 0.25,
          dataMigration: 0.2,
          testReadiness: 0.15,
          recommendationDecided: 0.15,
        },
      },
      assessedBy: 'admin@abcbank.demo',
      assessedAt: '2026-11-22T02:13:10.827831Z',
    })

    expect(result.id).toBe(1)
    expect(result.score).toBe(14)
    expect(result.dimensions.codeAnalysability).toBe(10)
    expect(result.dimensions.riskInverted).toBe(5)
    expect(result.dimensions.dataMigration).toBe(50)
    expect(result.dimensions.testReadiness).toBe(0)
    expect(result.dimensions.recommendationDecided).toBe(0)
    expect(result.dimensions.weights?.codeAnalysability).toBe(0.25)
  })

  it('maps approve/reject errors readably for reviewable items', () => {
    const alreadyDecided = {
      isAxiosError: true,
      response: { status: 400, data: { message: 'Mapping already decided' } },
    }
    expect(actionErrorMessage(alreadyDecided, 'mapping')).toContain('Already decided')
    expect(actionErrorMessage(alreadyDecided, 'mapping')).toContain('mapping')

    const forbidden = {
      isAxiosError: true,
      response: { status: 403, data: { message: 'Forbidden' } },
    }
    expect(actionErrorMessage(forbidden, 'API plan')).toContain('cannot approve or reject')
    expect(actionErrorMessage(forbidden, 'API plan')).toContain('API plan')
  })
})
