import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import Risks from './Risks'
import Readiness from './Readiness'
import TestCases from './TestCases'
import MigrationMappings from './MigrationMappings'
import ApiPlans from './ApiPlans'
import Approvals from './Approvals'

/**
 * Page-render tests: each page is rendered from the EXACT
 * JSON the live backend returned (fresh jar, admin login,
 * agents run for Payment Engine / Savings Account), passed through the
 * real normalisers — the same pattern as Dashboard.test.tsx. Before the
 * fix these tests failed at the normaliser level: risk factors
 * rendered empty, readiness bars all 0, test steps a double-numbered
 * blob, migration count 0, approvals summary "—", even though the
 * API-level tests passed.
 */
const liveFixtures = vi.hoisted(() => ({
  risk: {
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
  },
  readiness: {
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
  },
  testCases: [
    {
      id: 1,
      applicationName: 'Payment Engine',
      name: 'Deposit increases the account balance',
      category: 'UNIT',
      steps:
        '1. Log in as admin. 2. GET /api/v1/accounts/1 and note the balance. 3. POST /api/v1/accounts/1/transactions {type: DEPOSIT, amount: 100}.',
      expectedResult: '201 with a COMPLETED transaction; GET /api/v1/accounts/1 shows the balance up by exactly 100.',
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      reviewReason: null,
      createdAt: '2026-11-22T02:13:10.650062Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
    },
    {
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
    },
  ],
  mappings: [
    {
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
    },
    {
      id: 2,
      applicationName: 'Savings Account',
      sourceField: 'CUST_ACCT',
      targetEntity: 'Account',
      targetField: 'accountNumber',
      transformation: 'DIRECT_COPY: legacy customer account number is the new account number',
      confidence: 0.95,
      status: 'PENDING',
      reviewedBy: null,
      reviewedAt: null,
      reviewReason: null,
      createdAt: '2026-11-22T02:13:10.550020Z',
      approvalsReceived: 0,
      approvalsRequired: 1,
    },
  ],
  apiPlan: {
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
  },
  pending: [
    {
      targetType: 'RECOMMENDATION',
      targetId: 1,
      applicationName: 'Payment Engine',
      title: 'Recommend RE_ARCHITECT for Payment Engine',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.494260Z',
      approvalsReceived: 0,
      approvalsRequired: 2,
      decidedBy: [],
    },
    {
      targetType: 'TEST_CASE',
      targetId: 1,
      applicationName: 'Payment Engine',
      title: 'Deposit increases the account balance',
      status: 'PENDING',
      createdAt: '2026-11-22T02:13:10.650062Z',
      approvalsReceived: 1,
      approvalsRequired: 2,
      decidedBy: ['admin@abcbank.demo'],
    },
  ],
  migrationRun: {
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
  },
  applications: [
    { id: 1, name: 'Savings Account', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
    { id: 2, name: 'Payment Engine', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
  ],
}))

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getApplications: async () =>
      liveFixtures.applications.map((a, i) => actual.normalizeApplication(a, i)),
    getSystemInfo: async () => ({
      provider: 'mock',
      model: 'icbtc-mock-llm-1',
      version: '0.1.0-SNAPSHOT',
    }),
    listRisks: async () => [actual.normalizeRiskAssessment(liveFixtures.risk)],
    listReadiness: async () => [actual.normalizeReadinessAssessment(liveFixtures.readiness)],
    listTestCases: async () =>
      liveFixtures.testCases.map((t) => actual.normalizeTestCase(t)),
    listMigrationMappings: async () =>
      liveFixtures.mappings.map((m) => actual.normalizeMigrationMapping(m)),
    listApiPlans: async () => [actual.normalizeApiPlan(liveFixtures.apiPlan)],
    listPendingApprovals: async () =>
      liveFixtures.pending.map((p) => actual.normalizeApprovalQueueItem(p)),
    listEscalatedApprovals: async () => [],
    runDataMigration: async () => actual.normalizeAgentRun(liveFixtures.migrationRun),
  }
})

describe('Risk Assessment page (live backend payload)', () => {
  it('renders the factor text with points instead of "No risk factors listed."', async () => {
    render(
      <MemoryRouter>
        <Risks />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Inventory risk level HIGH')).toBeInTheDocument()
    expect(screen.getByText('30 points')).toBeInTheDocument()
    expect(screen.getByText('Legacy complexity 9/10')).toBeInTheDocument()
    expect(screen.getByText('27 points')).toBeInTheDocument()
    expect(screen.getByText('Share of 5 open critical defects')).toBeInTheDocument()
    expect(screen.queryByText('No risk factors listed.')).not.toBeInTheDocument()
    // Score and level still render.
    expect(screen.getByText('Score 95')).toBeInTheDocument()
    expect(screen.getByText('HIGH')).toBeInTheDocument()
  })
})

describe('Readiness Assessment page (live backend payload)', () => {
  it('renders the real dimension values instead of all 0', async () => {
    render(
      <MemoryRouter>
        <Readiness />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Payment Engine')).toBeInTheDocument()
    expect(screen.getByText('Readiness 14/100')).toBeInTheDocument()
    expect(screen.getByText('Code analysability')).toBeInTheDocument()
    expect(screen.getByText('Risk (inverted)')).toBeInTheDocument()
    expect(screen.getByText('Data migration')).toBeInTheDocument()
    expect(screen.getByText('Test readiness')).toBeInTheDocument()
    expect(screen.getByText('Recommendations decided')).toBeInTheDocument()
    // Dimension values from the live payload: 10 / 5 / 50 / 0 / 0.
    expect(screen.getByText('10')).toBeInTheDocument()
    expect(screen.getByText('50')).toBeInTheDocument()
    expect(screen.getAllByText('0')).toHaveLength(2)
  })
})

describe('Testing Assistant page (live backend payload)', () => {
  it('renders steps as a clean ordered list, not a double-numbered blob', async () => {
    render(
      <MemoryRouter>
        <TestCases />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Overdraft withdrawal is rejected and the balance is unchanged')).toBeInTheDocument()
    // "1. Log in as admin." opens both test cases' step lists.
    expect(screen.getAllByText('1. Log in as admin.')).toHaveLength(2)
    expect(screen.getByText('2. Note the balance of account 1.')).toBeInTheDocument()
    expect(screen.getByText('4. GET /api/v1/accounts/1.')).toBeInTheDocument()
    expect(screen.queryByText(/1\. 1\. Log in/)).not.toBeInTheDocument()
  })
})

describe('Data Migration page (live backend payload)', () => {
  it('renders the mappings and reports the generated count from mappingCount', async () => {
    render(
      <MemoryRouter>
        <MigrationMappings />
      </MemoryRouter>,
    )

    expect(await screen.findByText(/CUST_ID → Customer\.id/)).toBeInTheDocument()
    expect(screen.getByText(/CUST_ACCT → Account\.accountNumber/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Generate' }))
    expect(await screen.findByText(/generated 6 field mappings/)).toBeInTheDocument()
    expect(screen.queryByText(/generated 0 field mappings/)).not.toBeInTheDocument()
  })
})

describe('API Modernization page (live backend payload)', () => {
  it('renders the plan with its legacy interface and REST path', async () => {
    render(
      <MemoryRouter>
        <ApiPlans />
      </MemoryRouter>,
    )

    expect(await screen.findByText('SOAP SubmitPayment (PAY-001)')).toBeInTheDocument()
    expect(screen.getByText('/api/v1/accounts/{id}/transactions')).toBeInTheDocument()
    expect(screen.getByText('POST')).toBeInTheDocument()
  })
})

describe('Approvals page (live backend payload)', () => {
  it('renders the item titles and approval progress, with no "—" summary', async () => {
    render(
      <MemoryRouter>
        <Approvals />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Recommend RE_ARCHITECT for Payment Engine')).toBeInTheDocument()
    expect(screen.getByText('Deposit increases the account balance')).toBeInTheDocument()
    expect(screen.getByText('0 of 2 approvals')).toBeInTheDocument()
    expect(screen.getByText('1 of 2 approvals')).toBeInTheDocument()
    // The old page rendered item.summary here — the live backend sends no
    // summary, so every item showed "—". That element must be gone.
    expect(screen.queryByText('—')).not.toBeInTheDocument()
  })
})
