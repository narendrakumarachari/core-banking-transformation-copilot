import { describe, expect, it } from 'vitest'
import {
  actionErrorMessage,
  normalizeAgentRun,
  normalizeRecommendation,
} from './api'

/**
 * Contract test: pins the agent API response shapes to payloads
 * captured from a REAL jar run (fresh backend, admin login,
 * agents run for Payment Engine).
 *
 * Live shapes that the old tests got wrong (and that blanked the pages):
 * - legacy-analysis findings carry `languages` as a LIST (["COBOL",
 *   "Java"]) and complexityScore is 1–10 — there is NO `language`
 *   string and NO /100 scale; the run also carries complexityExplanation,
 *   sampleCount and hasSamples;
 * - a recommendation's `evidence` is the whole legacy-analysis findings
 *   OBJECT, not a string array — the old normaliser dropped it entirely,
 *   so the page always showed "No evidence listed."
 * If the backend renames a field, this test fails instead of the pages
 * rendering blank results.
 */
describe('agents contract', () => {
  const backendRun = {
    id: 1,
    agentType: 'legacy-code-analysis',
    targetType: 'APPLICATION',
    targetId: 2,
    targetName: 'Payment Engine',
    status: 'COMPLETED',
    summary: 'Analyzed 83 lines across 3 samples (COBOL, Java); complexity 9/10',
    findings: {
      languages: ['COBOL', 'Java'],
      totalLines: 83,
      sampleCount: 3,
      patterns: ['batch-job', 'soap-endpoint', 'hardcoded-business-rule', 'database-call', 'file-io'],
      businessRules: [
        '01  TXN-FEE-RATE      PIC 9V999 VALUE 0.015.',
        '01  TRANSACTION-LIMIT PIC 9(9)V99 VALUE 10000.00.',
        '01  LATE-FEE          PIC 9(5)V99 VALUE 25.00.',
      ],
      dependencies: ['Core Ledger', 'Payment Gateway', 'PAY-GATEWAY', 'CORE-LEDGER', 'FRAUD-DETECTION'],
      complexityScore: 9,
      complexityExplanation:
        'base 3, +1 extra language(s), +1 COBOL, +1 SOAP endpoint, +1 batch job, +1 with 3+ hardcoded rules, +1 with 3+ dependencies',
      riskFlags: [
        'COBOL codebase — scarce maintenance skills',
        'SOAP endpoint — legacy protocol, no longer supported by new channels',
        'Business rules hardcoded in source — changes require a code release',
        'Nightly batch dependency — constrained by the batch window',
        'Very high complexity — re-architecture risk',
        'Many downstream dependencies',
      ],
      hasSamples: true,
    },
    requestedBy: 'admin@abcbank.demo',
    startedAt: '2026-11-22T02:13:10.351860987Z',
    completedAt: '2026-11-22T02:13:10.415430772Z',
  }

  it('maps a legacy analysis run with object findings', () => {
    const result = normalizeAgentRun(backendRun)

    expect(result.id).toBe(1)
    expect(result.agentType).toBe('legacy-code-analysis')
    expect(result.targetName).toBe('Payment Engine')
    expect(result.status).toBe('COMPLETED')
    expect(result.summary).toContain('83 lines')
    expect(result.summary).toContain('complexity 9/10')
    // Live shape: languages is a LIST — there is no `language` string.
    expect(result.findings.languages).toEqual(['COBOL', 'Java'])
    expect(
      (result.findings as unknown as Record<string, unknown>).language,
    ).toBeUndefined()
    expect(result.findings.totalLines).toBe(83)
    expect(result.findings.sampleCount).toBe(3)
    expect(result.findings.patterns).toContain('soap-endpoint')
    expect(result.findings.businessRules).toHaveLength(3)
    expect(result.findings.businessRules[0]).toContain('TXN-FEE-RATE')
    expect(result.findings.dependencies).toContain('Core Ledger')
    // Complexity is 1–10, not /100.
    expect(result.findings.complexityScore).toBe(9)
    expect(result.findings.complexityExplanation).toContain('base 3')
    expect(result.findings.riskFlags).toContain('COBOL codebase — scarce maintenance skills')
    expect(result.requestedBy).toBe('admin@abcbank.demo')
  })

  it('maps a legacy analysis run with findings as a JSON string', () => {
    const result = normalizeAgentRun({
      ...backendRun,
      findings: JSON.stringify(backendRun.findings),
    })

    expect(result.findings.languages).toEqual(['COBOL', 'Java'])
    expect(result.findings.totalLines).toBe(83)
    expect(result.findings.patterns).toHaveLength(5)
    expect(result.findings.riskFlags).toContain('Many downstream dependencies')
  })

  it('tolerates a malformed findings string without crashing', () => {
    const result = normalizeAgentRun({ ...backendRun, findings: '{not json' })
    expect(result.findings.languages).toEqual([])
    expect(result.findings.patterns).toEqual([])
    expect(result.findings.totalLines).toBe(0)
  })

  const backendRecommendation = {
    id: 1,
    applicationName: 'Payment Engine',
    agentType: 'modernization-recommendation',
    strategy: 'RE_ARCHITECT',
    rationale:
      'Complexity 9/10 is too high to refactor safely in place. Current strategy is RE_ARCHITECT; this recommendation agrees with it. Risk level HIGH, complexity 9/10 (base 3, +1 extra language(s), +1 COBOL, +1 SOAP endpoint, +1 batch job, +1 with 3+ hardcoded rules, +1 with 3+ dependencies). Risk flags: COBOL codebase — scarce maintenance skills; SOAP endpoint — legacy protocol, no longer supported by new channels; Business rules hardcoded in source — changes require a code release; Nightly batch dependency — constrained by the batch window; Very high complexity — re-architecture risk; Many downstream dependencies.',
    evidence: {
      languages: ['COBOL', 'Java'],
      totalLines: 83,
      patterns: ['batch-job', 'soap-endpoint', 'hardcoded-business-rule', 'database-call', 'file-io'],
      businessRules: [
        '01  TXN-FEE-RATE      PIC 9V999 VALUE 0.015.',
        '01  TRANSACTION-LIMIT PIC 9(9)V99 VALUE 10000.00.',
        '01  LATE-FEE          PIC 9(5)V99 VALUE 25.00.',
      ],
      dependencies: ['Core Ledger', 'Payment Gateway', 'PAY-GATEWAY', 'CORE-LEDGER', 'FRAUD-DETECTION'],
      complexityScore: 9,
      riskFlags: [
        'COBOL codebase — scarce maintenance skills',
        'SOAP endpoint — legacy protocol, no longer supported by new channels',
        'Business rules hardcoded in source — changes require a code release',
        'Nightly batch dependency — constrained by the batch window',
        'Very high complexity — re-architecture risk',
        'Many downstream dependencies',
      ],
      hasSamples: true,
      currentStrategy: 'RE_ARCHITECT',
      riskLevel: 'HIGH',
      status: 'IN_MODERNIZATION',
    },
    effort: 'L',
    confidence: 0.85,
    status: 'PENDING',
    reviewedBy: null,
    reviewedAt: null,
    reviewReason: null,
    createdAt: '2026-11-22T02:13:10.494260Z',
    approvalsReceived: 0,
    approvalsRequired: 2,
  }

  it('maps a recommendation to the UI model', () => {
    const result = normalizeRecommendation(backendRecommendation)

    expect(result.id).toBe(1)
    expect(result.applicationName).toBe('Payment Engine')
    expect(result.strategy).toBe('RE_ARCHITECT')
    expect(result.rationale).toContain('Complexity 9/10 is too high to refactor safely in place')
    // Live evidence is an OBJECT — flattened into readable lines, not dropped.
    expect(result.evidence).toContain('Languages: COBOL, Java')
    expect(result.evidence).toContain('Lines analyzed: 83')
    expect(result.evidence).toContain('Complexity: 9/10')
    expect(result.evidence).toContain('Current strategy: RE_ARCHITECT')
    expect(result.evidence).toContain('Risk level: HIGH')
    expect(
      result.evidence.some((line) => line.includes('TXN-FEE-RATE')),
    ).toBe(true)
    expect(
      result.evidence.some((line) => line.includes('COBOL codebase — scarce maintenance skills')),
    ).toBe(true)
    expect(result.effort).toBe('L')
    expect(result.confidence).toBe(0.85)
    expect(result.status).toBe('PENDING')
    expect(result.approvalsReceived).toBe(0)
    expect(result.approvalsRequired).toBe(2)
  })

  it('maps approve/reject errors readably', () => {
    const alreadyDecided = {
      isAxiosError: true,
      response: { status: 400, data: { message: 'Recommendation already decided' } },
    }
    expect(actionErrorMessage(alreadyDecided)).toContain('Already decided')

    const forbidden = {
      isAxiosError: true,
      response: { status: 403, data: { message: 'Forbidden' } },
    }
    expect(actionErrorMessage(forbidden)).toContain('cannot approve or reject')
  })
})
