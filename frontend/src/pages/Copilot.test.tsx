import { render, screen, fireEvent } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import Copilot from './Copilot'

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: { username: 'architect@abcbank.demo', role: 'SOLUTION_ARCHITECT' } }),
}))

const run = {
  id: 7,
  title: 'SMS when a payment fails',
  traceId: 'abcdef1234',
  requestedBy: 'analyst@abcbank.demo',
  requestedAt: '2026-11-28T10:00:00Z',
  durationMs: 1200,
  aiSteps: 1,
  ruleSteps: 6,
  requirementAnalysisId: 42,
  steps: [
    { key: 'impact', title: 'Impact analysis', status: 'DONE', generatedBy: 'LLM', provenance: 'AI-generated (gemini/x, prompt requirement-impact@v1)', durationMs: 900, summary: 'Touches Payment Engine',
      data: { affectedSystems: [{ name: 'Payment Engine', reason: 'named' }], affectedEntities: [{ entity: 'Transaction' }], gaps: ['No acceptance criteria'], contradictions: [], validationNotes: [] } },
    { key: 'tests', title: 'Generated tests and coverage', status: 'DONE', generatedBy: 'RULE_ENGINE', provenance: 'Rule-generated (test-generation-rules@v1)', durationMs: 5, summary: '3 tests',
      data: { tests: [{ name: 'Verify C1', category: 'FUNCTIONAL', clauseRef: 'C1', testCaseId: 9 }], uncoveredClauses: [] } },
    { key: 'approval', title: 'Human approval gate', status: 'PENDING', generatedBy: 'HUMAN', provenance: 'Approval policy', durationMs: 0, summary: 'Awaits approval', data: {} },
  ],
}

const decide = vi.fn().mockResolvedValue({ finalStatus: 'PENDING', approvalsReceived: 1, approvalsRequired: 2, decidedBy: ['architect@abcbank.demo'] })

vi.mock('../services/api.ai', () => ({
  runCopilot: vi.fn(() => Promise.resolve(run)),
  listCopilotRuns: vi.fn(() => Promise.resolve([])),
  decideRequirement: (...args: unknown[]) => decide(...args),
  aiErrorMessage: () => 'error',
}))

describe('Copilot page', () => {
  it('shows every step with an honest AI / rule label and lets an approver decide', async () => {
    render(<MemoryRouter><Copilot /></MemoryRouter>)
    fireEvent.click(screen.getByRole('button', { name: /Run copilot/ }))
    expect(await screen.findByText(/Run #7: SMS when a payment fails/)).toBeInTheDocument()
    expect(screen.getByText('AI-generated')).toBeInTheDocument()
    expect(screen.getAllByText('Rule-generated').length).toBeGreaterThan(0)
    expect(screen.getByText('No acceptance criteria', { exact: false })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Approve analysis' }))
    expect(await screen.findByText(/1 of 2 approval/)).toBeInTheDocument()
    expect(decide).toHaveBeenCalledWith(42, 'approved', undefined)
  })
})
