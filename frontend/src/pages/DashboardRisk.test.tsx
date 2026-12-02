import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import Dashboard from './Dashboard'

/**
 * Dashboard risk-distribution chart + per-KPI source
 * labels. The base payload is the EXACT JSON the live backend returned;
 * the two new fields come from backend work
 * (DashboardService.java — the running jar predates them, so they are
 * not in the live capture yet):
 * - riskDistribution {low, medium, high} computed from the live 8-app
 *   inventory: LOW = Batch Processing, ATM Switch (2); MEDIUM = Savings
 *   Account, Customer Onboarding, Internet Banking (3); HIGH = Payment
 *   Engine, Loan Management, Core Ledger (3);
 * - sources map copied verbatim from DashboardService.java, except
 *   overallReadinessPct is "synthetic" here because 41 is the SEEDED
 *   value in this payload (the service reports "live" with the computed
 *   mean once readiness assessments exist).
 * The chart and the labels render only when the fields are present — an
 * older backend without them shows neither, instead of a made-up chart.
 */
const backendDashboard = vi.hoisted(() => ({
  totalLegacyApplications: 42,
  applicationsAnalyzed: 18,
  applicationsInModernization: 9,
  migrationCompletionPct: 34,
  highRiskApplications: 6,
  pendingApprovals: 11,
  dataMigrationProgressPct: 28,
  testPassRatePct: 87,
  openCriticalDefects: 5,
  overallReadinessPct: 41,
  migrationProgress: [
    { label: 'Jun', completedPct: 12 },
    { label: 'Jul', completedPct: 19 },
    { label: 'Aug', completedPct: 26 },
    { label: 'Sep', completedPct: 30 },
    { label: 'Oct', completedPct: 33 },
    { label: 'Nov', completedPct: 34 },
  ],
  recentAiActivities: [
    'Legacy Code Analysis Agent completed analysis of the Savings Account application',
    'Data Migration Agent suggested 14 field mappings for CUST_ACCT -> account',
    'Modernization Recommendation Agent recommended Refactor for the Payment Engine',
    'Risk Assessment Agent flagged a high-severity dependency risk on the Loan Management system',
    'Knowledge Assistant answered 23 questions about the payment failure workflow',
  ],
  alerts: [
    '6 high-risk applications have no approved modernization strategy yet',
    '11 approvals are pending, 3 of them older than 7 days',
    'Data migration is at 28% — behind the 40% milestone for this quarter',
  ],
  riskDistribution: { low: 2, medium: 3, high: 3 },
  sources: {
    totalLegacyApplications: 'synthetic',
    applicationsAnalyzed: 'live',
    applicationsInModernization: 'live',
    migrationCompletionPct: 'synthetic',
    highRiskApplications: 'live',
    pendingApprovals: 'live',
    dataMigrationProgressPct: 'live',
    testPassRatePct: 'synthetic',
    openCriticalDefects: 'synthetic',
    overallReadinessPct: 'synthetic',
    riskDistribution: 'live',
    recentAiActivities: 'live',
    alerts: 'live',
  },
}))

const backendApplications = vi.hoisted(() => [
  { id: 1, name: 'Savings Account', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
  { id: 2, name: 'Payment Engine', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
  { id: 3, name: 'Loan Management', domain: 'Lending', status: 'ANALYZED', riskLevel: 'HIGH', modernizationStrategy: 'REFACTOR' },
  { id: 4, name: 'Customer Onboarding', domain: 'Customer', status: 'NOT_STARTED', riskLevel: 'MEDIUM', modernizationStrategy: 'REPLACE' },
  { id: 5, name: 'Batch Processing', domain: 'Operations', status: 'IN_MODERNIZATION', riskLevel: 'LOW', modernizationStrategy: 'REPLATFORM' },
  { id: 6, name: 'Internet Banking', domain: 'Channels', status: 'NOT_STARTED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
  { id: 7, name: 'Core Ledger', domain: 'Accounts', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
  { id: 8, name: 'ATM Switch', domain: 'Channels', status: 'ANALYZED', riskLevel: 'LOW', modernizationStrategy: 'REHOST' },
])

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getDashboardSummary: async () => actual.normalizeSummary(backendDashboard),
    getApplications: async () =>
      backendApplications.map((a, i) => actual.normalizeApplication(a, i)),
    isBackendUnavailable: () => false,
  }
})

describe('Dashboard (risk distribution + source labels)', () => {
  it('renders the risk-distribution chart and labels each KPI live vs synthetic', async () => {
    render(
      <MemoryRouter>
        <Dashboard />
      </MemoryRouter>,
    )

    // Risk-distribution chart from the live inventory counts.
    expect(await screen.findByText('Risk distribution')).toBeInTheDocument()
    expect(screen.getByText('2 low · 3 medium · 3 high-risk applications.')).toBeInTheDocument()
    // Per-KPI source labels: 5 live KPI cards + the risk-distribution
    // card caption = 6 "Live data"; 5 synthetic KPI cards + the readiness
    // card's repeated caption = 6 "Synthetic data".
    expect(screen.getAllByText('Live data')).toHaveLength(6)
    expect(screen.getAllByText('Synthetic data')).toHaveLength(6)
  })
})
