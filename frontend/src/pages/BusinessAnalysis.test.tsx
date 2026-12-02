import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import BusinessAnalysisPage from './BusinessAnalysis'

const control = vi.hoisted(() => ({
  runShouldFailWith: null as number | null,
  history: [] as Array<Record<string, unknown>>,
}))

const demoApps = vi.hoisted(() => [
  { id: '1', name: 'Savings Account', code: '', type: 'Accounts', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR', migrationProgressPct: 0, owner: '' },
  { id: '2', name: 'Payment Engine', code: '', type: 'Payments', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT', migrationProgressPct: 0, owner: '' },
])

const stmt = vi.hoisted(
  () =>
    (text: string, chunkId: number, documentId: number, documentTitle: string, label = 'documented') => ({
      text,
      label,
      chunkId,
      documentId,
      documentTitle,
      source: `Internal product documentation / ${documentTitle.toLowerCase().replaceAll(' ', '-')}.md`,
    }),
)

/** Live backend shape: every item is {text, label, chunkId, documentId,
 * documentTitle, source}; citations live inline, gaps are assumed items. */
const runPayload = vi.hoisted(() => ({
  id: 1,
  applicationName: 'Savings Account',
  topic: 'interest lifecycle',
  status: 'COMPLETED',
  summary: "Business analysis of Savings Account — 'interest lifecycle': 2 step(s), 2 rule(s), 1 lifecycle state(s)",
  workflowSteps: [
    stmt('The ABC Bank Savings Account is the bank\u2019s standard interest-bearing deposit account.', 1, 1, 'ABC Bank Savings Account — Product Guide'),
    stmt('Interest is accrued daily and posted monthly.', 18, 5, 'Core Banking Nightly Batch Schedule'),
  ],
  lifecycleStates: [
    stmt('Once approved, the offer letter states the principal and the annual interest rate.', 11, 3, 'Loan Origination Process'),
  ],
  businessRules: [
    stmt('Every savings account earns interest at a variable annual rate, currently 3.25 percent.', 1, 1, 'ABC Bank Savings Account — Product Guide'),
    stmt('Interest is paid on balances up to 250,000 US dollars; above that a reduced rate of 1.50 percent applies.', 3, 1, 'ABC Bank Savings Account — Product Guide'),
  ],
  gaps: [
    stmt('No documented workflow found for dormant-account interest handling.', 0, 0, '', 'assumed'),
  ],
  confidence: 0.82,
  analysedBy: 'admin@abcbank.demo',
  analysedAt: '2026-11-20T14:23:19.265310Z',
}))

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getApplications: async () => demoApps,
    listBusinessAnalyses: async () =>
      control.history.map((item) => actual.normalizeBusinessAnalysis(item)),
    runBusinessAnalysis: async (applicationName: string, topic: string) => {
      if (control.runShouldFailWith) {
        const status = control.runShouldFailWith
        throw Object.assign(new Error(`Request failed with status ${status}`), {
          isAxiosError: true,
          response: { status, data: { message: 'error' } },
        })
      }
      return actual.normalizeBusinessAnalysis({ ...runPayload, applicationName, topic })
    },
    getBusinessAnalysis: async (id: number) => {
      const found = control.history.find((item) => item.id === id)
      return actual.normalizeBusinessAnalysis(found ?? runPayload)
    },
    businessAnalysisErrorMessage: (error: unknown) => {
      const status = (error as { response?: { status?: number } })?.response?.status
      if (status === 400) return 'Topic is required — enter a topic of up to 500 characters.'
      if (status === 404) return 'Unknown application — pick one from the inventory.'
      if (status === 403) return 'Your role cannot run the Business Analysis Agent.'
      return 'An unexpected error occurred. Please try again.'
    },
  }
})

function renderPage(history: Array<Record<string, unknown>> = []) {
  control.runShouldFailWith = null
  control.history = history
  return render(
    <MemoryRouter>
      <BusinessAnalysisPage />
    </MemoryRouter>,
  )
}

describe('BusinessAnalysis page', () => {
  it('renders the form with the application, topic input and suggested topics', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText(/Savings Account — Accounts/)).toBeInTheDocument())
    expect(screen.getByLabelText('Topic')).toBeInTheDocument()
    expect(screen.getByText('interest lifecycle')).toBeInTheDocument()
    expect(screen.getByText('account opening')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /run analysis/i })).toBeInTheDocument()
  })

  it('runs the agent and renders steps, rules, citations and documented/assumed labels', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText(/Savings Account — Accounts/)).toBeInTheDocument())
    fireEvent.click(screen.getByText('interest lifecycle'))
    fireEvent.click(screen.getByRole('button', { name: /run analysis/i }))

    await waitFor(() =>
      expect(screen.getByRole('heading', { name: 'interest lifecycle — Savings Account' })).toBeInTheDocument(),
    )
    // Each statement appears in its own section, in Sources (excerpt) and
    // in the documented list — so assert occurrences, not single matches.
    expect(screen.getAllByText(/interest-bearing deposit account/)).toHaveLength(3)
    expect(screen.getAllByText(/currently 3.25 percent/)).toHaveLength(2)
    expect(screen.getAllByText(/250,000 US dollars/)).toHaveLength(3)
    expect(screen.getAllByText(/ABC Bank Savings Account — Product Guide/)).toHaveLength(5)
    expect(screen.getByText('Confidence: 82%')).toBeInTheDocument()
    expect(screen.getAllByText('Documented')).toHaveLength(5)
    expect(screen.getByText('No documented workflow found for dormant-account interest handling.')).toBeInTheDocument()
    expect(screen.getAllByText('Assumed')).toHaveLength(1)
    expect(
      screen.getByText(/Assumed statements are gaps in the documents, not facts/),
    ).toBeInTheDocument()
  })

  it('shows a validation error when the topic is blank', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText(/Savings Account — Accounts/)).toBeInTheDocument())
    fireEvent.click(screen.getByRole('button', { name: /run analysis/i }))
    await waitFor(() =>
      expect(
        screen.getByText('Topic is required — enter a topic of up to 500 characters.'),
      ).toBeInTheDocument(),
    )
  })

  it('shows a readable error when the backend rejects the topic (400)', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText(/Savings Account — Accounts/)).toBeInTheDocument())
    control.runShouldFailWith = 400
    fireEvent.change(screen.getByLabelText('Topic'), { target: { value: 'interest lifecycle' } })
    fireEvent.click(screen.getByRole('button', { name: /run analysis/i }))
    await waitFor(() =>
      expect(
        screen.getByText('Topic is required — enter a topic of up to 500 characters.'),
      ).toBeInTheDocument(),
    )
  })

  it('shows a readable error for an unknown application (404)', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText(/Savings Account — Accounts/)).toBeInTheDocument())
    control.runShouldFailWith = 404
    fireEvent.change(screen.getByLabelText('Topic'), { target: { value: 'interest lifecycle' } })
    fireEvent.click(screen.getByRole('button', { name: /run analysis/i }))
    await waitFor(() =>
      expect(screen.getByText('Unknown application — pick one from the inventory.')).toBeInTheDocument(),
    )
  })

  it('lists past analyses and opens one on click', async () => {
    renderPage([{ ...runPayload, id: 7, topic: 'loan origination', applicationName: 'Loan Management' }])
    await waitFor(() => expect(screen.getByText(/loan origination — Loan Management/)).toBeInTheDocument())
    fireEvent.click(screen.getByText(/loan origination — Loan Management/))
    await waitFor(() =>
      expect(
        screen.getByRole('heading', { name: 'loan origination — Loan Management' }),
      ).toBeInTheDocument(),
    )
  })
})
