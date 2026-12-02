import { describe, expect, it, vi } from 'vitest'
import api, {
  businessAnalysisErrorMessage,
  normalizeBusinessAnalysis,
  normalizeBusinessStatement,
  runBusinessAnalysis,
} from './api'

/**
 * Contract test: pins the Business Analysis Agent's LIVE backend
 * response shapes, captured from a real jar run —
 * POST /v1/agents/business-analysis/run {applicationName, topic} ->
 * AgentRunResponse {status, summary, findings: {analysisId, topic,
 * stepCount, ruleCount, lifecycleCount, gapCount, confidence, covered}};
 * GET /v1/business-analyses/{id} -> {id, applicationName, topic, summary,
 * workflowSteps[], lifecycleStates[], businessRules[], gaps[],
 * confidence, analysedBy, analysedAt}, where every step/lifecycle/rule/gap
 * item is {text, label, chunkId, documentId, documentTitle, source} —
 * citations live inline on the statements, not as a top-level list.
 * The first version of this test pinned an invented shape and the page
 * rendered blank against the live backend; this version pins the real one.
 */
const stmt = (text: string, chunkId: number, documentId: number, documentTitle: string, label = 'documented') => ({
  text,
  label,
  chunkId,
  documentId,
  documentTitle,
  source: `Internal product documentation / ${documentTitle.toLowerCase().replaceAll(' ', '-')}.md`,
})

const liveDetail = {
  id: 1,
  applicationName: 'Savings Account',
  topic: 'interest',
  summary: "Business analysis of Savings Account — 'interest': 3 step(s), 2 rule(s), 1 lifecycle state(s)",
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
}

describe('business analysis contract', () => {
  it('maps a full analysis in the live backend shape', () => {
    const analysis = normalizeBusinessAnalysis(liveDetail)

    expect(analysis.id).toBe(1)
    expect(analysis.applicationName).toBe('Savings Account')
    expect(analysis.topic).toBe('interest')
    expect(analysis.workflowSteps).toHaveLength(2)
    expect(analysis.workflowSteps[0].text).toContain('interest-bearing deposit account')
    expect(analysis.lifecycleStates).toHaveLength(1)
    expect(analysis.businessRules).toHaveLength(2)
    expect(analysis.businessRules[0].text).toContain('currently 3.25 percent')
    expect(analysis.businessRules[1].text).toContain('250,000')
    expect(analysis.gaps).toHaveLength(1)
    expect(analysis.gaps[0].label).toBe('assumed')
    // Citations are derived from the statements: chunks 1, 18, 11, 3.
    expect(analysis.citations.map((c) => c.chunkId).sort((a, b) => a - b)).toEqual([1, 3, 11, 18])
    expect(analysis.citations[0].excerpt).toContain('interest-bearing deposit account')
    expect(analysis.confidence).toBe(0.82)
    expect(analysis.createdAt).toBe('2026-11-20T14:23:19.265310Z')
    // Documented/assumed is derived from the statements' own labels.
    const documented = analysis.documentedVsAssumed.filter((i) => i.label === 'documented')
    const assumed = analysis.documentedVsAssumed.filter((i) => i.label === 'assumed')
    expect(documented).toHaveLength(5)
    expect(assumed).toHaveLength(1)
    expect(assumed[0].statement).toContain('dormant-account')
  })

  it('runBusinessAnalysis fetches the full analysis by findings.analysisId', async () => {
    const postSpy = vi.spyOn(api, 'post').mockResolvedValueOnce({
      data: {
        id: 5,
        agentType: 'business-analysis',
        targetName: 'Savings Account',
        status: 'COMPLETED',
        summary: "Business analysis of Savings Account — 'interest': 3 step(s), 2 rule(s)",
        findings: { analysisId: 1, topic: 'interest', stepCount: 2, ruleCount: 2, confidence: 0.82, covered: true },
      },
    } as never)
    const getSpy = vi.spyOn(api, 'get').mockResolvedValueOnce({ data: liveDetail } as never)

    const analysis = await runBusinessAnalysis('Savings Account', 'interest')

    expect(postSpy).toHaveBeenCalledWith('/v1/agents/business-analysis/run', {
      applicationName: 'Savings Account',
      topic: 'interest',
    })
    expect(getSpy).toHaveBeenCalledWith('/v1/business-analyses/1')
    expect(analysis.id).toBe(1)
    expect(analysis.businessRules).toHaveLength(2)
    expect(analysis.businessRules[0].text).toContain('3.25 percent')
    postSpy.mockRestore()
    getSpy.mockRestore()
  })

  it('maps business rules arriving as a JSON string', () => {
    const analysis = normalizeBusinessAnalysis({
      id: 2,
      applicationName: 'Payment Engine',
      topic: 'payment failure handling',
      status: 'COMPLETED',
      workflowSteps: [],
      lifecycleStates: [],
      businessRules: JSON.stringify([
        stmt('Transaction fee rate is 0.015 per transaction.', 7, 2, 'Payment failure investigation workflow'),
      ]),
      gaps: [],
      confidence: 0.7,
      analysedAt: '',
    })

    expect(analysis.businessRules).toHaveLength(1)
    expect(normalizeBusinessStatement(analysis.businessRules[0]).text).toContain('0.015')
  })

  it('turns a plain assumptions list into assumed items', () => {
    const analysis = normalizeBusinessAnalysis({
      id: 3,
      applicationName: 'Loan Management',
      topic: 'loan origination',
      status: 'COMPLETED',
      workflowSteps: [],
      lifecycleStates: [],
      businessRules: [],
      gaps: [],
      confidence: 0.6,
      assumptions: ['Underwriting takes two business days.'],
      analysedAt: '',
    })

    expect(analysis.documentedVsAssumed).toEqual([
      { statement: 'Underwriting takes two business days.', label: 'assumed' },
    ])
  })

  it('tolerates missing fields without crashing', () => {
    const analysis = normalizeBusinessAnalysis({ id: 4 })
    expect(analysis.applicationName).toBe('')
    expect(analysis.workflowSteps).toEqual([])
    expect(analysis.businessRules).toEqual([])
    expect(analysis.gaps).toEqual([])
    expect(analysis.citations).toEqual([])
    expect(analysis.documentedVsAssumed).toEqual([])
    expect(analysis.confidence).toBe(0)
  })

  it('explains a 400 as a bad topic', () => {
    const error = Object.assign(new Error('Bad Request'), {
      isAxiosError: true,
      response: { status: 400, data: { message: 'topic must not be blank' } },
    })
    expect(businessAnalysisErrorMessage(error)).toBe(
      'Topic is required — enter a topic of up to 500 characters.',
    )
  })

  it('explains a 404 as an unknown application', () => {
    const error = Object.assign(new Error('Not Found'), {
      isAxiosError: true,
      response: { status: 404, data: { message: 'Application not found' } },
    })
    expect(businessAnalysisErrorMessage(error)).toBe(
      'Unknown application — pick one from the inventory.',
    )
  })

  it('explains a 403 as a role problem', () => {
    const error = Object.assign(new Error('Forbidden'), {
      isAxiosError: true,
      response: { status: 403, data: { message: 'Forbidden' } },
    })
    expect(businessAnalysisErrorMessage(error)).toBe(
      'Your role cannot run the Business Analysis Agent.',
    )
  })

  it('explains an unreachable backend', () => {
    const error = Object.assign(new Error('Network Error'), { isAxiosError: true })
    expect(businessAnalysisErrorMessage(error)).toBe(
      'Cannot reach the server. Check that the backend is running.',
    )
  })
})
