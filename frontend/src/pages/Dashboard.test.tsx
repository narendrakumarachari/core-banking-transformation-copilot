import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import Dashboard from './Dashboard'

/**
 * Render test that closes gap: the dashboard is rendered from
 * the EXACT JSON the live backend returns, passed
 * through the real normaliser. Before contract fix this test
 * failed — readiness rendered 0%, activities were generic, alerts blank,
 * and the migration chart empty — even though the API-level tests passed.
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
}))

const backendApplications = vi.hoisted(() => [
  { id: 1, name: 'Savings Account', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
  { id: 2, name: 'Payment Engine', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
  { id: 3, name: 'Loan Management', domain: 'Lending', status: 'ANALYZED', riskLevel: 'HIGH', modernizationStrategy: 'REFACTOR' },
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

describe('Dashboard page (live backend payload)', () => {
  it('renders the real KPIs, activities, alerts, chart and inventory', async () => {
    render(
      <MemoryRouter>
        <Dashboard />
      </MemoryRouter>,
    )

    // Readiness comes from the backend field overallReadinessPct.
    // It renders twice: the KPI card and the readiness card.
    expect((await screen.findAllByText('41%')).length).toBe(2)
    expect(screen.getAllByText('Transformation readiness').length).toBeGreaterThan(0)
    // KPIs from the live payload.
    expect(screen.getByText('Total legacy applications')).toBeInTheDocument()
    expect(screen.getAllByText('42').length).toBeGreaterThan(0)
    expect(screen.getByText('Migration completion')).toBeInTheDocument()
    expect(screen.getByText('34%')).toBeInTheDocument()
    // AI activities arrive as plain strings — their text must render.
    expect(
      await screen.findByText(
        'Legacy Code Analysis Agent completed analysis of the Savings Account application',
      ),
    ).toBeInTheDocument()
    expect(
      screen.getByText('Modernization Recommendation Agent recommended Refactor for the Payment Engine'),
    ).toBeInTheDocument()
    // Alerts arrive as plain strings — their messages must render.
    expect(
      screen.getByText('6 high-risk applications have no approved modernization strategy yet'),
    ).toBeInTheDocument()
    expect(
      screen.getByText('Data migration is at 28% — behind the 40% milestone for this quarter'),
    ).toBeInTheDocument()
    // Migration chart has data, so the empty state must not show.
    expect(screen.queryByText('No migration progress data yet.')).not.toBeInTheDocument()
    // Inventory table shows the real applications.
    expect(screen.getByText('Payment Engine')).toBeInTheDocument()
    expect(screen.getByText('Loan Management')).toBeInTheDocument()
    // Live backend data must not be labelled as demo data.
    expect(screen.queryByText('Backend unavailable — showing demo data.')).not.toBeInTheDocument()
    expect(screen.queryByText('Demo data')).not.toBeInTheDocument()
  })
})
