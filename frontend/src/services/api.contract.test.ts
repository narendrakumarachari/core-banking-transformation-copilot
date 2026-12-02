import { describe, expect, it } from 'vitest'
import { normalizeApplication, normalizeSummary } from './api'

/**
 * Contract test: the payloads below are the EXACT JSON the Spring Boot
 * backend returns. If the backend renames a field
 * or changes a shape, this test fails instead of the dashboard silently
 * rendering 0% / blank rows — which is what happened before
 * this test existed.
 */
describe('backend contract', () => {
  const backendDashboard = {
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
  }

  it('maps the live dashboard payload to the UI model', () => {
    const summary = normalizeSummary(backendDashboard)

    expect(summary.totalApplications).toBe(42)
    expect(summary.applicationsAnalyzed).toBe(18)
    expect(summary.migrationCompletionPct).toBe(34)
    expect(summary.highRiskApplications).toBe(6)
    expect(summary.pendingApprovals).toBe(11)
    expect(summary.dataMigrationProgressPct).toBe(28)
    expect(summary.testPassRatePct).toBe(87)
    expect(summary.openCriticalDefects).toBe(5)
    // The field the old normaliser missed: overallReadinessPct.
    expect(summary.readinessPct).toBe(41)

    expect(summary.migrationProgress).toHaveLength(6)
    expect(summary.migrationProgress[5]).toEqual({ label: 'Nov', completedPct: 34 })

    // Activities arrive as plain strings — their text must survive.
    expect(summary.recentActivities).toHaveLength(5)
    expect(summary.recentActivities[0].title).toBe(
      'Legacy Code Analysis Agent completed analysis of the Savings Account application',
    )
    expect(summary.recentActivities[2].title).toContain('Refactor for the Payment Engine')

    // Alerts arrive as plain strings — their messages must survive.
    expect(summary.alerts).toHaveLength(3)
    expect(summary.alerts[0].message).toBe(
      '6 high-risk applications have no approved modernization strategy yet',
    )
    expect(summary.alerts[0].severity).toBe('high')
    expect(summary.alerts[2].message).toContain('28%')
  })

  it('maps the live applications payload to the UI model', () => {
    const backendApps = [
      { id: 1, name: 'Savings Account', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
      { id: 2, name: 'Payment Engine', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
      { id: 3, name: 'Loan Management', domain: 'Lending', status: 'ANALYZED', riskLevel: 'HIGH', modernizationStrategy: 'REFACTOR' },
    ]

    const apps = backendApps.map((a, i) => normalizeApplication(a, i))

    expect(apps[0].id).toBe('1')
    expect(apps[0].name).toBe('Savings Account')
    expect(apps[0].type).toBe('Accounts')
    expect(apps[0].domain).toBe('Accounts')
    expect(apps[0].status).toBe('ANALYZED')
    expect(apps[0].riskLevel).toBe('MEDIUM')
    expect(apps[0].modernizationStrategy).toBe('REFACTOR')
    expect(apps[1].id).toBe('2')
    expect(apps[1].modernizationStrategy).toBe('RE_ARCHITECT')
  })
})
