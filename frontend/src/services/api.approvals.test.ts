import { describe, expect, it } from 'vitest'
import {
  approvalProgressNotice,
  delegationErrorMessage,
  normalizeApiPlan,
  normalizeApprovalDecision,
  normalizeApprovalDelegation,
  normalizeApprovalQueueItem,
  normalizeMigrationMapping,
  normalizeRecommendation,
  normalizeTestCase,
} from './api'

/**
 * Contract test: pins the approval-workflow API response shapes
 * to payloads captured from a REAL jar run (fresh backend,
 * admin login; test case 1 approved once by admin, one delegation created
 * and then deleted again).
 *
 * Live shape that the old tests got wrong: a pending queue item has NO
 * `summary` field — the title is the description. The old test pinned an
 * invented `summary`, so the Approvals page rendered "—" for every item.
 * approve/reject responses also include approvalsReceived /
 * approvalsRequired; an item stays PENDING until the required number of
 * DISTINCT approvers have approved, and a rejection closes it immediately.
 * If the backend renames a field, this test fails instead of the pages
 * rendering blank results.
 */
describe('approval workflow contract', () => {
  it('maps a pending queue item (no summary field — title is the description)', () => {
    const item = normalizeApprovalQueueItem({
      targetType: 'TEST_CASE',
      targetId: 1,
      applicationName: 'Payment Engine',
      title: 'Deposit increases the account balance',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.650062Z',
      approvalsReceived: 1,
      approvalsRequired: 2,
      decidedBy: ['admin@abcbank.demo'],
    })

    expect(item.targetType).toBe('TEST_CASE')
    expect(item.targetId).toBe(1)
    expect(item.applicationName).toBe('Payment Engine')
    expect(item.title).toBe('Deposit increases the account balance')
    // Live: no summary field at all — the page must render the title.
    expect(item.summary).toBeUndefined()
    expect(item.approvalsReceived).toBe(1)
    expect(item.approvalsRequired).toBe(2)
    expect(item.decidedBy).toEqual(['admin@abcbank.demo'])
    expect(item.ageDays).toBeUndefined()
    expect(item.escalated).toBe(false)
  })

  it('maps an escalated queue item with age and flag', () => {
    // No live escalated item exists in a fresh system (nothing is 7 days
    // old — GET /api/v1/approvals/escalated returned []),
    // so this pins the same live queue-item shape plus the two fields the
    // backend computes on read for stale items (ageDays, escalated: true).
    const item = normalizeApprovalQueueItem({
      targetType: 'TEST_CASE',
      targetId: 1,
      applicationName: 'Payment Engine',
      title: 'Deposit increases the account balance',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.650062Z',
      approvalsReceived: 1,
      approvalsRequired: 2,
      decidedBy: ['admin@abcbank.demo'],
      ageDays: 10,
      escalated: true,
    })

    expect(item.ageDays).toBe(10)
    expect(item.escalated).toBe(true)
    expect(item.approvalsReceived).toBe(1)
    expect(item.title).toBe('Deposit increases the account balance')
  })

  it('maps a decision history entry', () => {
    const decision = normalizeApprovalDecision({
      id: 1,
      targetType: 'TEST_CASE',
      targetId: 1,
      decidedBy: 'admin@abcbank.demo',
      decision: 'APPROVED',
      reason: null,
      decidedAt: '2026-11-22T02:14:41.188819Z',
    })

    expect(decision.decidedBy).toBe('admin@abcbank.demo')
    expect(decision.decision).toBe('APPROVED')
    expect(decision.reason).toBeNull()
  })

  it('maps a delegation scoped to all types', () => {
    const allTypes = normalizeApprovalDelegation({
      id: 1,
      delegator: 'architect@abcbank.demo',
      delegate: 'pm@abcbank.demo',
      targetType: null,
      active: true,
      expiresAt: '2026-12-31T00:00:00Z',
      createdAt: '2026-11-22T02:14:41.312323344Z',
    })
    expect(allTypes.targetType).toBeNull()
    expect(allTypes.active).toBe(true)
    expect(allTypes.delegate).toBe('pm@abcbank.demo')
    expect(allTypes.delegator).toBe('architect@abcbank.demo')
  })

  it('carries multi-approver counts on the four reviewable item types', () => {
    const rec = normalizeRecommendation({
      id: 1,
      applicationName: 'Payment Engine',
      strategy: 'RE_ARCHITECT',
      rationale: 'Complexity 9/10 is too high to refactor safely in place.',
      evidence: { languages: ['COBOL', 'Java'], complexityScore: 9 },
      effort: 'L',
      confidence: 0.85,
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.494260Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    })
    expect(rec.approvalsReceived).toBe(0)
    expect(rec.approvalsRequired).toBe(2)

    const mapping = normalizeMigrationMapping({
      id: 1,
      applicationName: 'Savings Account',
      sourceField: 'CUST_ID',
      targetEntity: 'Customer',
      targetField: 'id',
      transformation: 'LOOKUP: resolve the customer by legacy id before linking the account',
      confidence: 0.8,
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.550020Z',
      approvalsReceived: 0,
      approvalsRequired: 1,
    })
    expect(mapping.approvalsReceived).toBe(0)
    expect(mapping.approvalsRequired).toBe(1)

    const plan = normalizeApiPlan({
      id: 1,
      applicationName: 'Payment Engine',
      legacyInterface: 'SOAP SubmitPayment (PAY-001)',
      httpMethod: 'POST',
      restPath: '/api/v1/accounts/{id}/transactions',
      description: 'Replaces the SOAP payment submission.',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.618285Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    })
    expect(plan.approvalsReceived).toBe(0)
    expect(plan.approvalsRequired).toBe(2)

    const testCase = normalizeTestCase({
      id: 3,
      applicationName: 'Payment Engine',
      name: 'Overdraft withdrawal is rejected and the balance is unchanged',
      category: 'BOUNDARY',
      steps:
        '1. Log in as admin. 2. Note the balance of account 1. 3. POST /api/v1/accounts/1/transactions {type: WITHDRAWAL, amount: 999999}. 4. GET /api/v1/accounts/1.',
      expectedResult: 'The withdrawal returns 400 with an insufficient-funds error; the balance is unchanged.',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.694131Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    })
    expect(testCase.approvalsReceived).toBe(0)
    expect(testCase.approvalsRequired).toBe(2)
    expect(testCase.steps).toHaveLength(4)
  })

  it('reports progress when the first of two approvals lands, and nothing once decided', () => {
    const stillPending = approvalProgressNotice({
      status: 'PENDING',
      approvalsReceived: 1,
      approvalsRequired: 2,
    })
    expect(stillPending).toBe('Approval recorded — 1 of 2 approvals. Still pending.')

    const decided = approvalProgressNotice({
      status: 'APPROVED',
      approvalsReceived: 2,
      approvalsRequired: 2,
    })
    expect(decided).toBeNull()

    const noCounts = approvalProgressNotice({ status: 'PENDING' })
    expect(noCounts).toBeNull()
  })

  it('explains a delegation 403 as an admin-only action', () => {
    const forbidden = {
      isAxiosError: true,
      response: { status: 403, data: { message: 'Forbidden' } },
    }
    expect(delegationErrorMessage(forbidden)).toBe('Only administrators can manage delegations.')
  })
})
