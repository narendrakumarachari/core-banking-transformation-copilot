import axios from 'axios'
import { installAuth } from './authInterceptors'
import type {
  AgentRun,
  ApiPlan,
  Application,
  ApprovalDecision,
  ApprovalDelegation,
  ApprovalQueueItem,
  AuditEvent,
  BankingAccount,
  BankingCustomer,
  BankingLoan,
  BankingSummary,
  BankingTransaction,
  BusinessAnalysis,
  BusinessStatement,
  DashboardSummary,
  DependencyGraph,
  DocumentedVsAssumedItem,
  FieldMapping,
  KnowledgeAnswer,
  KnowledgeCitation,
  KnowledgeDocument,
  KpiSource,
  LegacyAnalysisFindings,
  LegacyEvidenceItem,
  LoginRequest,
  LoginResponse,
  MigrationMapping,
  ReadinessAssessment,
  ReadinessChecklistItem,
  ReadinessDimensions,
  ReconciliationResult,
  Recommendation,
  RiskAssessment,
  RiskDistribution,
  RiskFactor,
  RiskItem,
  SystemInfo,
  TestCase,
} from '../types'
import { DEMO_APPLICATIONS, DEMO_DASHBOARD } from '../data/demo'

export const TOKEN_KEY = 'icbtc_token'
export const USER_KEY = 'icbtc_user'

/**
 * API base URL.
 * - Dev: '/api' — Vite proxies it to http://localhost:8080 (vite.config.ts).
 * - Prod: set VITE_API_URL, e.g. https://icbtc.abcbank.internal/api
 */
const baseURL = import.meta.env.VITE_API_URL as string | undefined
const api = axios.create({
  baseURL: baseURL && baseURL.length > 0 ? baseURL : '/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

// in-memory bearer token + transparent refresh via the HttpOnly cookie.
installAuth(api)

/** Backend is unreachable (not running, network error, 5xx). Not an auth failure. */
export function isBackendUnavailable(error: unknown): boolean {
  if (!axios.isAxiosError(error)) return false
  return !error.response || error.response.status >= 500
}

export function authErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.response?.status === 401) return 'Invalid username or password.'
    if (error.response?.status === 403) return 'Your account is not authorized for this application.'
    if (!error.response) return 'Cannot reach the server. Check that the backend is running, or use the demo data notice on this page.'
    const data = error.response.data as { message?: string } | undefined
    if (data?.message) return data.message
    return `Request failed (${error.response.status}). Please try again.`
  }
  return 'An unexpected error occurred. Please try again.'
}

export async function login(credentials: LoginRequest): Promise<LoginResponse> {
  const { data } = await api.post<LoginResponse>('/v1/auth/login', credentials)
  return data
}

/* ------------------------------------------------------------------ */
/* Dashboard summary — tolerant normalisation.                         */
/* The backend contract names the fields as in DashboardSummary; the  */
/* normaliser also accepts common variants (e.g. totalLegacyApplications */
/* or snake_case) so a field rename on the backend does not blank the   */
/* whole dashboard. Unknown/missing fields fall back to 0 / [].         */
/* ------------------------------------------------------------------ */

function num(value: unknown): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : 0
}

/**
 * A 1-based line number. The backend sends evidence `line` as a JSON string
 * ("9") — its evidence map is String→String — so numeric strings parse;
 * anything else is 0. (A plain num() would turn every
 * line into 0.)
 */
function lineNum(value: unknown): number {
  if (typeof value === 'number' && Number.isFinite(value)) return Math.trunc(value)
  if (typeof value === 'string') {
    const trimmed = value.trim()
    if (/^-?\d+$/.test(trimmed)) return parseInt(trimmed, 10)
  }
  return 0
}

function pickNum(record: Record<string, unknown>, ...keys: string[]): number {
  for (const key of keys) {
    if (key in record) return num(record[key])
  }
  return 0
}

function normalizeSummary(raw: unknown): DashboardSummary {
  const r = (raw ?? {}) as Record<string, unknown>
  const progressRaw = Array.isArray(r.migrationProgress) ? r.migrationProgress : []
  const activitiesRaw = Array.isArray(r.recentActivities)
    ? r.recentActivities
    : Array.isArray(r.recentAiActivities)
      ? r.recentAiActivities
      : []
  const alertsRaw = Array.isArray(r.alerts) ? r.alerts : []
  // risk distribution + per-KPI source labels, present
  // only on newer backends — absent means "unknown", never a lie.
  const distRaw = (r.riskDistribution ?? {}) as Record<string, unknown>
  const riskDistribution: RiskDistribution | undefined =
    typeof distRaw.low === 'number' ||
    typeof distRaw.medium === 'number' ||
    typeof distRaw.high === 'number'
      ? {
          low: num(distRaw.low),
          medium: num(distRaw.medium),
          high: num(distRaw.high),
        }
      : undefined
  const sourcesRaw = (r.sources ?? {}) as Record<string, unknown>
  const sources: Record<string, KpiSource> = {}
  for (const [key, value] of Object.entries(sourcesRaw)) {
    if (value === 'live' || value === 'synthetic') sources[key] = value
  }
  return {
    totalApplications: pickNum(r, 'totalApplications', 'totalLegacyApplications', 'total_applications'),
    applicationsAnalyzed: pickNum(r, 'applicationsAnalyzed', 'analyzedApplications', 'applications_analyzed'),
    applicationsInModernization: pickNum(r, 'applicationsInModernization', 'inModernization', 'applications_in_modernization'),
    migrationCompletionPct: pickNum(r, 'migrationCompletionPct', 'migrationCompletionPercentage', 'migration_completion_pct'),
    highRiskApplications: pickNum(r, 'highRiskApplications', 'highRisk', 'high_risk_applications'),
    pendingApprovals: pickNum(r, 'pendingApprovals', 'pending_approvals'),
    dataMigrationProgressPct: pickNum(r, 'dataMigrationProgressPct', 'dataMigrationProgress', 'data_migration_progress_pct'),
    testPassRatePct: pickNum(r, 'testPassRatePct', 'testPassRate', 'test_pass_rate_pct'),
    openCriticalDefects: pickNum(r, 'openCriticalDefects', 'criticalDefects', 'open_critical_defects'),
    // Backend field name: overallReadinessPct.
    readinessPct: pickNum(r, 'overallReadinessPct', 'readinessPct', 'readinessPercentage', 'transformationReadinessPct', 'readiness_pct'),
    migrationProgress: progressRaw.map((p, i) => {
      const point = (p ?? {}) as Record<string, unknown>
      return {
        label: typeof point.label === 'string' ? point.label : `Period ${i + 1}`,
        completedPct: pickNum(point, 'completedPct', 'value', 'percentage'),
      }
    }),
    // The backend sends activities as plain strings (recentAiActivities);
    // accept those directly, and still accept the richer object shape.
    recentActivities: activitiesRaw.map((a, i) => {
      if (typeof a === 'string') {
        return {
          id: `activity-${i}`,
          title: a,
          description: '',
          timestamp: '',
          agent: 'ICBTC',
        }
      }
      const item = (a ?? {}) as Record<string, unknown>
      return {
        id: typeof item.id === 'string' ? item.id : `activity-${i}`,
        title: typeof item.title === 'string' ? item.title : 'AI activity',
        description: typeof item.description === 'string' ? item.description : '',
        timestamp: typeof item.timestamp === 'string' ? item.timestamp : '',
        agent: typeof item.agent === 'string' ? item.agent : 'ICBTC',
      }
    }),
    // The backend sends alerts as plain strings; infer a severity from the
    // wording so the list renders with its message instead of blank rows.
    alerts: alertsRaw.map((a, i) => {
      if (typeof a === 'string') {
        const lower = a.toLowerCase()
        const severity = /critical/.test(lower)
          ? 'critical'
          : /high-risk|high risk/.test(lower)
            ? 'high'
            : /pending|behind/.test(lower)
              ? 'medium'
              : 'info'
        return {
          id: `alert-${i}`,
          severity: severity as DashboardSummary['alerts'][number]['severity'],
          message: a,
        }
      }
      const item = (a ?? {}) as Record<string, unknown>
      const severity = typeof item.severity === 'string' ? item.severity.toLowerCase() : 'info'
      return {
        id: typeof item.id === 'string' ? item.id : `alert-${i}`,
        severity: (['critical', 'high', 'medium', 'low'].includes(severity) ? severity : 'info') as DashboardSummary['alerts'][number]['severity'],
        message: typeof item.message === 'string' ? item.message : '',
      }
    }),
    ...(riskDistribution ? { riskDistribution } : {}),
    ...(Object.keys(sources).length > 0 ? { sources } : {}),
  }
}

export { normalizeSummary }

export async function getDashboardSummary(): Promise<DashboardSummary> {
  const { data } = await api.get<unknown>('/v1/dashboard/summary')
  return normalizeSummary(data)
}

function normalizeApplication(raw: unknown, index: number): Application {
  const r = (raw ?? {}) as Record<string, unknown>
  // Backend ApplicationSummary: id is a NUMBER, and it carries `domain` and
  // `modernizationStrategy` (no code / type / owner / migrationProgressPct).
  const id = r.id
  const domain = typeof r.domain === 'string' ? r.domain : ''
  return {
    id: typeof id === 'string' ? id : typeof id === 'number' ? String(id) : `app-${index}`,
    name: typeof r.name === 'string' ? r.name : 'Unnamed application',
    code: typeof r.code === 'string' ? r.code : '',
    type: typeof r.type === 'string' ? r.type : domain,
    domain,
    status: typeof r.status === 'string' ? r.status : 'LEGACY',
    riskLevel: typeof r.riskLevel === 'string' ? r.riskLevel : 'MEDIUM',
    modernizationStrategy: typeof r.modernizationStrategy === 'string' ? r.modernizationStrategy : '',
    migrationProgressPct: pickNum(r, 'migrationProgressPct', 'migrationProgress', 'migration_progress_pct'),
    owner: typeof r.owner === 'string' ? r.owner : '',
  }
}

export { normalizeApplication }

export async function getApplications(): Promise<Application[]> {
  const { data } = await api.get<unknown>('/v1/applications')
  const list = Array.isArray(data)
    ? data
    : Array.isArray((data as Record<string, unknown> | null)?.content)
      ? ((data as Record<string, unknown>).content as unknown[])
      : []
  return list.map((item, i) => normalizeApplication(item, i))
}

/** Demo fallbacks, used only when the backend is unreachable. Labelled as demo data by callers. */
export const demoDashboard: DashboardSummary = DEMO_DASHBOARD
export const demoApplications: Application[] = DEMO_APPLICATIONS

/* ------------------------------------------------------------------ */
/* core banking domain. Paged responses arrive as Spring      */
/* PagedModel ({ content, page }) or, for nested lists, plain arrays.  */
/* ------------------------------------------------------------------ */

function pageContent<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[]
  const record = (data ?? {}) as Record<string, unknown>
  return Array.isArray(record.content) ? (record.content as T[]) : []
}

export async function getBankingSummary(): Promise<BankingSummary> {
  const { data } = await api.get<BankingSummary>('/v1/banking/summary')
  return data
}

/** domain normalisers — the new fields are optional, so
 * older backends (which do not send them) still render, with "—" shown
 * for the missing values instead of a crash. */
export function normalizeCustomer(raw: unknown): BankingCustomer {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    customerNumber: str(r.customerNumber),
    firstName: str(r.firstName),
    lastName: str(r.lastName),
    fullName: str(r.fullName) || `${str(r.firstName)} ${str(r.lastName)}`.trim(),
    email: str(r.email),
    phone: str(r.phone),
    dateOfBirth: nullableStr(r.dateOfBirth),
    address: str(r.address),
    type: str(r.type),
    status: str(r.status),
    createdAt: str(r.createdAt),
    kycStatus: nullableStr(r.kycStatus),
  }
}

export function normalizeAccount(raw: unknown): BankingAccount {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    accountNumber: str(r.accountNumber),
    customerId: num(r.customerId),
    customerName: str(r.customerName),
    type: str(r.type),
    currency: str(r.currency),
    balance: num(r.balance),
    status: str(r.status),
    openedAt: str(r.openedAt),
    availableBalance: typeof r.availableBalance === 'number' ? r.availableBalance : null,
  }
}

export function normalizeTransaction(raw: unknown): BankingTransaction {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    transactionRef: str(r.transactionRef),
    accountId: num(r.accountId),
    accountNumber: str(r.accountNumber),
    type: str(r.type),
    amount: num(r.amount),
    currency: str(r.currency),
    description: str(r.description),
    status: str(r.status),
    relatedAccountNumber: nullableStr(r.relatedAccountNumber),
    createdAt: str(r.createdAt),
    debitAccountNumber: nullableStr(r.debitAccountNumber),
    creditAccountNumber: nullableStr(r.creditAccountNumber),
  }
}

export function normalizeLoan(raw: unknown): BankingLoan {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    loanNumber: str(r.loanNumber),
    customerId: num(r.customerId),
    customerName: str(r.customerName),
    accountId: typeof r.accountId === 'number' ? r.accountId : null,
    accountNumber: nullableStr(r.accountNumber),
    type: str(r.type),
    principalAmount: num(r.principalAmount),
    interestRateAnnualPct: num(r.interestRateAnnualPct),
    termMonths: num(r.termMonths),
    outstandingBalance: num(r.outstandingBalance),
    status: str(r.status),
    disbursedAt: str(r.disbursedAt),
    emi: typeof r.emi === 'number' ? r.emi : null,
    repaymentStatus: nullableStr(r.repaymentStatus),
  }
}

export async function getCustomers(): Promise<BankingCustomer[]> {
  const { data } = await api.get<unknown>('/v1/customers?size=100')
  return pageContent<unknown>(data).map((item) => normalizeCustomer(item))
}

export async function getAccounts(): Promise<BankingAccount[]> {
  const { data } = await api.get<unknown>('/v1/accounts?size=100')
  return pageContent<unknown>(data).map((item) => normalizeAccount(item))
}

export async function getLoans(): Promise<BankingLoan[]> {
  const { data } = await api.get<unknown>('/v1/loans?size=100')
  return pageContent<unknown>(data).map((item) => normalizeLoan(item))
}

export async function getAccountTransactions(accountId: number): Promise<BankingTransaction[]> {
  const { data } = await api.get<unknown>(`/v1/accounts/${accountId}/transactions?size=20`)
  return pageContent<unknown>(data).map((item) => normalizeTransaction(item))
}

/** record a loan repayment; returns the updated loan. */
export async function repayLoan(loanId: number, amount: number): Promise<BankingLoan> {
  const { data } = await api.post<unknown>(`/v1/loans/${loanId}/repayments`, { amount })
  return normalizeLoan(data)
}

/** apply interest to an account; returns the updated account. */
export async function applyInterest(
  accountId: number,
  payload: { annualRatePct: number; days: number },
): Promise<BankingAccount> {
  const { data } = await api.post<unknown>(`/v1/accounts/${accountId}/interest`, payload)
  return normalizeAccount(data)
}

/** transaction reconciliation report. */
export async function getReconciliation(): Promise<ReconciliationResult> {
  const { data } = await api.get<unknown>('/v1/banking/reconciliation')
  return (data ?? {}) as ReconciliationResult
}

/** set a customer's KYC status; returns the updated customer. */
export async function updateCustomerKyc(customerId: number, status: string): Promise<BankingCustomer> {
  const { data } = await api.post<unknown>(`/v1/customers/${customerId}/kyc`, { status })
  return normalizeCustomer(data)
}

export async function postTransaction(
  accountId: number,
  payload: { type: string; amount: number; description?: string },
): Promise<BankingTransaction> {
  const { data } = await api.post<BankingTransaction>(
    `/v1/accounts/${accountId}/transactions`,
    payload,
  )
  return data
}

/* ------------------------------------------------------------------ */
/* Knowledge Assistant + RAG.                                */
/* The backend contract: POST /v1/knowledge/ask {question} ->           */
/* {answer, citations[], confidence, provider, model, disclaimer};     */
/* GET /v1/knowledge/documents -> PagedModel {content, page}.           */
/* The normaliser tolerates missing/renamed fields so a contract drift  */
/* shows an empty answer, never a crash — and the contract test below   */
/* pins the exact backend payload.                                      */
/* ------------------------------------------------------------------ */

function str(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function normalizeCitation(raw: unknown): KnowledgeCitation {
  const c = (raw ?? {}) as Record<string, unknown>
  return {
    chunkId: num(c.chunkId),
    documentId: num(c.documentId),
    documentTitle: str(c.documentTitle),
    source: str(c.source),
    excerpt: str(c.excerpt),
    score: num(c.score),
  }
}

export function normalizeKnowledgeAnswer(raw: unknown): KnowledgeAnswer {
  const r = (raw ?? {}) as Record<string, unknown>
  const citationsRaw = Array.isArray(r.citations) ? r.citations : []
  return {
    answer: str(r.answer),
    citations: citationsRaw.map((c) => normalizeCitation(c)),
    confidence: num(r.confidence),
    provider: str(r.provider) || 'mock',
    model: str(r.model),
    disclaimer: str(r.disclaimer),
    grounding: (r.grounding as KnowledgeAnswer['grounding']) ?? null,
  }
}

export async function askKnowledge(question: string): Promise<KnowledgeAnswer> {
  // The answer can come from the LLM, whose fallback chain may try several models when the
  // first is busy (20 s each): wait as long as the other AI calls (120 s), not the 15 s default.
  const { data } = await api.post<unknown>('/v1/knowledge/ask', { question }, { timeout: 120000 })
  return normalizeKnowledgeAnswer(data)
}

export async function getKnowledgeDocuments(): Promise<KnowledgeDocument[]> {
  const { data } = await api.get<unknown>('/v1/knowledge/documents?size=100')
  return pageContent<KnowledgeDocument>(data)
}

export async function ingestKnowledgeDocument(payload: {
  title: string
  source: string
  content: string
}): Promise<KnowledgeDocument> {
  const { data } = await api.post<KnowledgeDocument>('/v1/knowledge/documents', payload)
  return data
}

/* ------------------------------------------------------------------ */
/* the LLM provider the backend actually runs with.   */
/* GET /api/v1/system/info returns {provider, model, version} on newer  */
/* backends. On an older backend (404) the provider/model are read      */
/* from one knowledge-ask response instead — never invented, and the     */
/* result is cached for the session so pages do not re-ask on every     */
/* render. Returns null when neither source is reachable, so the chip   */
/* shows no provider claim rather than a wrong one.                     */
/* ------------------------------------------------------------------ */

let systemInfoPromise: Promise<SystemInfo | null> | null = null

export function getSystemInfo(): Promise<SystemInfo | null> {
  if (!systemInfoPromise) {
    systemInfoPromise = (async (): Promise<SystemInfo | null> => {
      try {
        const { data } = await api.get<SystemInfo>('/v1/system/info')
        if (data && typeof data.provider === 'string' && data.provider) {
          return {
            provider: data.provider,
            model: typeof data.model === 'string' ? data.model : '',
            version: typeof data.version === 'string' ? data.version : '',
          }
        }
      } catch {
        // Not reachable: the chip shows no provider claim. (No fallback question to the
        // knowledge assistant - that would spend LLM tokens on every page load.)
      }
      return null
    })()
  }
  return systemInfoPromise
}

/** Test helper: forget the cached system info so a test can re-resolve it. */
export function resetSystemInfoCache(): void {
  systemInfoPromise = null
}

/* ------------------------------------------------------------------ */
/* first AI agents: Legacy Code Analysis + Modernization     */
/* Recommendations. Findings may arrive as an object or a JSON string;  */
/* the normaliser accepts both so the page never crashes on the shape.  */
/* ------------------------------------------------------------------ */

function strArray(value: unknown): string[] {
  if (Array.isArray(value)) return value.filter((v): v is string => typeof v === 'string')
  if (typeof value === 'string' && value.length > 0) return [value]
  return []
}

export function normalizeLegacyFindings(raw: unknown): LegacyAnalysisFindings {
  let parsed: unknown = raw
  if (typeof raw === 'string') {
    try {
      parsed = JSON.parse(raw) as unknown
    } catch {
      parsed = {}
    }
  }
  const f = (parsed ?? {}) as Record<string, unknown>
  // Live backend shape: `languages` is a LIST
  // (["COBOL", "Java"]) and complexityScore is 1–10. The old code read a
  // `language` string, which the backend never sends — the page always
  // showed "Language: —". A lone `language` string is still tolerated.
  const languages = strArray(f.languages)
  if (languages.length === 0 && typeof f.language === 'string' && f.language) {
    languages.push(f.language)
  }
  // dependency graph + file/line evidence, when the
  // backend ships them. Absent on older backends — rendered as "none".
  const graphRaw = (f.dependencyGraph ?? {}) as Record<string, unknown>
  const nodesRaw = Array.isArray(graphRaw.nodes) ? graphRaw.nodes : []
  const edgesRaw = Array.isArray(graphRaw.edges) ? graphRaw.edges : []
  const dependencyGraph: DependencyGraph | null =
    nodesRaw.length > 0 || edgesRaw.length > 0
      ? {
          nodes: nodesRaw.map((n) => {
            const node = (n ?? {}) as Record<string, unknown>
            return { id: str(node.id), label: str(node.label) || str(node.id), type: str(node.type) }
          }),
          edges: edgesRaw.map((e) => {
            const edge = (e ?? {}) as Record<string, unknown>
            return { from: str(edge.from), to: str(edge.to) }
          }),
        }
      : null
  const evidence: LegacyEvidenceItem[] = Array.isArray(f.evidence)
    ? f.evidence.map((e) => {
        const item = (e ?? {}) as Record<string, unknown>
        return { file: str(item.file), line: lineNum(item.line), excerpt: str(item.excerpt) }
      })
    : []
  return {
    languages,
    totalLines: num(f.totalLines),
    patterns: strArray(f.patterns),
    businessRules: strArray(f.businessRules),
    dependencies: strArray(f.dependencies),
    complexityScore: num(f.complexityScore),
    complexityExplanation: typeof f.complexityExplanation === 'string' ? f.complexityExplanation : undefined,
    sampleCount: typeof f.sampleCount === 'number' ? f.sampleCount : undefined,
    riskFlags: strArray(f.riskFlags),
    dependencyGraph,
    evidence,
  }
}

export function normalizeAgentRun(raw: unknown): AgentRun {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    agentType: str(r.agentType) || 'LEGACY_CODE_ANALYSIS',
    targetName: str(r.targetName) || str(r.applicationName),
    status: str(r.status),
    summary: str(r.summary),
    findings: normalizeLegacyFindings(r.findings),
    findingsJson: parseFindingsJson(r.findings),
    requestedBy: str(r.requestedBy),
    startedAt: str(r.startedAt),
    completedAt: str(r.completedAt),
  }
}

/** Findings as a plain object, whether they arrived as one or as a JSON string. */
function parseFindingsJson(raw: unknown): Record<string, unknown> {
  if (typeof raw === 'string') {
    try {
      const parsed = JSON.parse(raw) as unknown
      return (parsed ?? {}) as Record<string, unknown>
    } catch {
      return {}
    }
  }
  return (raw ?? {}) as Record<string, unknown>
}

export function normalizeRecommendation(raw: unknown): Recommendation {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    agentType: str(r.agentType) || 'MODERNIZATION_RECOMMENDATION',
    strategy: str(r.strategy),
    rationale: str(r.rationale),
    evidence: normalizeEvidence(r.evidence),
    effort: str(r.effort),
    confidence: num(r.confidence),
    status: str(r.status) || 'PENDING',
    requestedBy: str(r.requestedBy),
    reviewedBy: typeof r.reviewedBy === 'string' ? r.reviewedBy : null,
    reviewReason: typeof r.reviewReason === 'string' ? r.reviewReason : null,
    createdAt: str(r.createdAt),
    reviewedAt: typeof r.reviewedAt === 'string' ? r.reviewedAt : null,
    ...approvalCounts(r),
    // benefits / risks / dependencies as separate lists,
    // and the estimate disclaimer. Absent on older backends.
    benefits: strArray(r.benefits),
    risks: strArray(r.risks),
    dependencies: strArray(r.dependencies),
    estimateDisclaimer: nullableStr(r.estimateDisclaimer),
  }
}

/**
 * Recommendation evidence, live shape: the backend
 * ships the whole legacy-analysis findings OBJECT (languages, totalLines,
 * patterns, businessRules, dependencies, complexityScore, riskFlags,
 * currentStrategy, riskLevel) — not a string array. The old code ran
 * strArray() on it and dropped everything, so the page always showed
 * "No evidence listed." Flatten the object into readable lines; a string
 * array (older payloads) is kept as-is.
 */
export function normalizeEvidence(raw: unknown): string[] {
  if (Array.isArray(raw)) return strArray(raw)
  if (typeof raw === 'string' && raw.length > 0) return [raw]
  if (raw === null || typeof raw !== 'object') return []
  const e = raw as Record<string, unknown>
  const lines: string[] = []
  const languages = strArray(e.languages)
  if (languages.length > 0) lines.push(`Languages: ${languages.join(', ')}`)
  if (typeof e.totalLines === 'number') lines.push(`Lines analyzed: ${e.totalLines.toLocaleString()}`)
  const patterns = strArray(e.patterns)
  if (patterns.length > 0) lines.push(`Patterns: ${patterns.join(', ')}`)
  const rules = strArray(e.businessRules)
  for (const rule of rules) lines.push(`Business rule: ${rule}`)
  const deps = strArray(e.dependencies)
  if (deps.length > 0) lines.push(`Dependencies: ${deps.join(', ')}`)
  if (typeof e.complexityScore === 'number') lines.push(`Complexity: ${e.complexityScore}/10`)
  const flags = strArray(e.riskFlags)
  for (const flag of flags) lines.push(`Risk: ${flag}`)
  if (typeof e.currentStrategy === 'string' && e.currentStrategy) {
    lines.push(`Current strategy: ${e.currentStrategy}`)
  }
  if (typeof e.riskLevel === 'string' && e.riskLevel) {
    lines.push(`Risk level: ${e.riskLevel}`)
  }
  return lines
}

/** multi-approver counts, when the backend reports them. */
function approvalCounts(raw: Record<string, unknown>): {
  approvalsReceived?: number
  approvalsRequired?: number
} {
  const received = num(raw.approvalsReceived)
  const required = num(raw.approvalsRequired)
  if (received === 0 && required === 0) return {}
  return { approvalsReceived: received, approvalsRequired: required }
}

/**
 * Notice text after an approve, honouring the multi-approver workflow:
 * returns the "still pending" progress notice when the item needs more
 * approvals, otherwise null so the caller can use its own "approved" text.
 */
export function approvalProgressNotice(updated: {
  status: string
  approvalsReceived?: number
  approvalsRequired?: number
}): string | null {
  if (
    updated.status === 'PENDING' &&
    typeof updated.approvalsReceived === 'number' &&
    typeof updated.approvalsRequired === 'number' &&
    updated.approvalsRequired > 0
  ) {
    return `Approval recorded — ${updated.approvalsReceived} of ${updated.approvalsRequired} approvals. Still pending.`
  }
  return null
}

/** Readable message for delegation failures: only administrators may manage them. */
export function delegationErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.response?.status === 403) {
      return 'Only administrators can manage delegations.'
    }
    if (!error.response) {
      return 'Cannot reach the server. Check that the backend is running.'
    }
    const data = error.response.data as { message?: string } | undefined
    if (data?.message) return data.message
    return `Request failed (${error.response.status}). Please try again.`
  }
  return 'An unexpected error occurred. Please try again.'
}

/** Readable message for approve/reject failures: 400 = already decided, 403 = role not allowed. */
export function actionErrorMessage(error: unknown, itemLabel = 'recommendation'): string {
  if (axios.isAxiosError(error)) {
    if (error.response?.status === 400) {
      return `Already decided — this ${itemLabel} was already approved or rejected.`
    }
    if (error.response?.status === 403) {
      return `Your role cannot approve or reject ${itemLabel}s.`
    }
    if (!error.response) {
      return 'Cannot reach the server. Check that the backend is running.'
    }
    const data = error.response.data as { message?: string } | undefined
    if (data?.message) return data.message
    return `Request failed (${error.response.status}). Please try again.`
  }
  return 'An unexpected error occurred. Please try again.'
}

export async function runLegacyAnalysis(
  applicationName: string,
  source?: { sourceCode: string; fileName: string },
): Promise<AgentRun> {
  // optional source code upload — the backend analyses
  // the supplied code instead of the seeded sample when present.
  const body =
    source && source.sourceCode.trim().length > 0
      ? { applicationName, sourceCode: source.sourceCode, fileName: source.fileName }
      : { applicationName }
  const { data } = await api.post<unknown>('/v1/agents/legacy-analysis/run', body)
  return normalizeAgentRun(data)
}

export async function runRecommendation(applicationName: string): Promise<Recommendation> {
  const { data } = await api.post<unknown>('/v1/agents/recommendations/run', { applicationName })
  return normalizeRecommendation(data)
}

export async function listRecommendations(): Promise<Recommendation[]> {
  const { data } = await api.get<unknown>('/v1/recommendations?size=100')
  return pageContent<unknown>(data).map((item) => normalizeRecommendation(item))
}

export async function getRecommendation(id: number): Promise<Recommendation> {
  const { data } = await api.get<unknown>(`/v1/recommendations/${id}`)
  return normalizeRecommendation(data)
}

export async function approveRecommendation(id: number): Promise<Recommendation> {
  const { data } = await api.post<unknown>(`/v1/recommendations/${id}/approve`)
  return normalizeRecommendation(data)
}

export async function rejectRecommendation(id: number, reason: string): Promise<Recommendation> {
  const { data } = await api.post<unknown>(`/v1/recommendations/${id}/reject`, { reason })
  return normalizeRecommendation(data)
}

/* ------------------------------------------------------------------ */
/* remaining AI agents: Data Migration, API Modernization,   */
/* Testing, Risk Assessment, Readiness. The run endpoints return an     */
/* AgentRun whose findings shape differs per agent; the raw findings    */
/* are kept on AgentRun.findingsJson so result pages can read them.     */
/* Reviewable items (mappings, API plans, test cases) share the         */
/* PENDING -> APPROVED / REJECTED lifecycle and the approve/reject      */
/* endpoints; risks and readiness assessments are read-only.            */
/* ------------------------------------------------------------------ */

function nullableStr(value: unknown): string | null {
  return typeof value === 'string' ? value : null
}

function reviewFields(raw: Record<string, unknown>): {
  status: string
  reviewedBy: string | null
  reviewedAt: string | null
  reviewReason: string | null
} {
  return {
    status: str(raw.status) || 'PENDING',
    reviewedBy: nullableStr(raw.reviewedBy),
    reviewedAt: nullableStr(raw.reviewedAt),
    reviewReason: nullableStr(raw.reviewReason),
  }
}

export function normalizeFieldMapping(raw: unknown): FieldMapping {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    sourceField: str(r.sourceField),
    targetEntity: str(r.targetEntity),
    targetField: str(r.targetField),
    transformation: str(r.transformation),
    confidence: num(r.confidence),
  }
}

export function normalizeMigrationMapping(raw: unknown): MigrationMapping {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    sourceField: str(r.sourceField),
    targetEntity: str(r.targetEntity),
    targetField: str(r.targetField),
    transformation: str(r.transformation),
    confidence: num(r.confidence),
    ...reviewFields(r),
    ...approvalCounts(r),
    // source/target types, AI explanation, validation
    // status. Absent on older backends.
    sourceType: nullableStr(r.sourceType),
    targetType: nullableStr(r.targetType),
    aiExplanation: nullableStr(r.aiExplanation),
    validationStatus: nullableStr(r.validationStatus),
  }
}

/** ask for clarification on a mapping — it moves to
 * NEEDS_CLARIFICATION. Returns the updated mapping. */
export async function requestMappingClarification(id: number, reason: string): Promise<MigrationMapping> {
  const { data } = await api.post<unknown>(`/v1/migration/mappings/${id}/request-clarification`, { reason })
  return normalizeMigrationMapping(data)
}

export function normalizeApiPlan(raw: unknown): ApiPlan {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    legacyInterface: str(r.legacyInterface),
    httpMethod: str(r.httpMethod),
    restPath: str(r.restPath),
    description: str(r.description),
    ...reviewFields(r),
    ...approvalCounts(r),
    // generated spec/templates and compat notes.
    openApiSpec: nullableStr(r.openApiSpec),
    controllerTemplate: nullableStr(r.controllerTemplate),
    dtoTemplate: nullableStr(r.dtoTemplate),
    serviceInterfaceTemplate: nullableStr(r.serviceInterfaceTemplate),
    backwardCompatNotes: nullableStr(r.backwardCompatNotes),
    versioningNotes: nullableStr(r.versioningNotes),
  }
}

export function normalizeTestCase(raw: unknown): TestCase {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    name: str(r.name),
    category: str(r.category),
    steps: splitSteps(r.steps),
    expectedResult: str(r.expectedResult),
    ...reviewFields(r),
    ...approvalCounts(r),
    // generated templates + traceability. Absent on
    // older backends.
    junitTemplate: nullableStr(r.junitTemplate),
    apiAutomationTemplate: nullableStr(r.apiAutomationTemplate),
    sqlValidationQuery: nullableStr(r.sqlValidationQuery),
    requirementRef: nullableStr(r.requirementRef),
    coverageNote: nullableStr(r.coverageNote),
  }
}

/**
 * Test-case steps, live shape: ONE string with
 * numbered steps ("1. Log in as admin. 2. GET /api/v1/accounts/1 …").
 * The old code wrapped it as an array, so the page rendered one row
 * "1. 1. Log in as admin. 2. …" — a double-numbered blob. Split on the
 * step numbers and strip the "N. " prefix from each step; a real array
 * is kept as-is.
 */
export function splitSteps(raw: unknown): string[] {
  if (Array.isArray(raw)) return strArray(raw)
  if (typeof raw !== 'string' || raw.trim().length === 0) return []
  const text = raw.trim()
  // Numbered steps ("1. … 2. …") — keep only the SEQUENTIAL markers
  // (1, 2, 3, …), so in-sentence numbers such as "account 1." or "v1"
  // never split a step. If the text does not start with "1. ", the whole
  // string is one step.
  const marker = /(\d+)\.\s+/g
  const starts: { index: number; num: number; end: number }[] = []
  let m: RegExpExecArray | null
  while ((m = marker.exec(text)) !== null) {
    starts.push({ index: m.index, num: Number(m[1]), end: m.index + m[0].length })
  }
  const sequential: typeof starts = []
  let expected = 1
  for (const s of starts) {
    if (s.num === expected) {
      sequential.push(s)
      expected += 1
    }
  }
  if (sequential.length === 0 || sequential[0].index !== 0) return [text]
  const steps: string[] = []
  for (let i = 0; i < sequential.length; i++) {
    const start = sequential[i].end
    const end = i + 1 < sequential.length ? sequential[i + 1].index : text.length
    steps.push(text.slice(start, end).trim())
  }
  return steps.filter(Boolean)
}

/** One risk factor, live shape: {factor, points}. */
export function normalizeRiskFactor(raw: unknown): RiskFactor {
  if (typeof raw === 'string') return { factor: raw }
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    factor: str(r.factor),
    points: typeof r.points === 'number' ? r.points : undefined,
  }
}

export function normalizeRiskAssessment(raw: unknown): RiskAssessment {
  const r = (raw ?? {}) as Record<string, unknown>
  // Live backend shape: factors is an array of
  // OBJECTS [{"factor": "…", "points": 30}, …]. The old code ran strArray()
  // on it, which drops every object — the page always showed
  // "No risk factors listed."
  const factorsRaw = Array.isArray(r.factors) ? r.factors : []
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    score: num(r.score),
    level: str(r.level),
    factors: factorsRaw.map((f) => normalizeRiskFactor(f)),
    mitigations: strArray(r.mitigations),
    assessedBy: str(r.assessedBy),
    assessedAt: str(r.assessedAt),
  }
}

export function normalizeReadinessDimensions(raw: unknown): ReadinessDimensions {
  const r = (raw ?? {}) as Record<string, unknown>
  // Live backend keys: codeAnalysability /
  // riskInverted / dataMigration / testReadiness / recommendationDecided
  // (+ weights). The old code read code/risk/migration/testing/decisions,
  // which the backend never sends — every bar rendered 0. The old keys
  // are still accepted as a fallback.
  const weightsRaw = (r.weights ?? {}) as Record<string, unknown>
  const weights =
    typeof weightsRaw.codeAnalysability === 'number'
      ? {
          codeAnalysability: num(weightsRaw.codeAnalysability),
          riskInverted: num(weightsRaw.riskInverted),
          dataMigration: num(weightsRaw.dataMigration),
          testReadiness: num(weightsRaw.testReadiness),
          recommendationDecided: num(weightsRaw.recommendationDecided),
        }
      : undefined
  return {
    codeAnalysability: pickNum(r, 'codeAnalysability', 'code'),
    riskInverted: pickNum(r, 'riskInverted', 'risk'),
    dataMigration: pickNum(r, 'dataMigration', 'migration'),
    testReadiness: pickNum(r, 'testReadiness', 'testing'),
    recommendationDecided: pickNum(r, 'recommendationDecided', 'decisions'),
    ...(weights ? { weights } : {}),
  }
}

export function normalizeReadinessAssessment(raw: unknown): ReadinessAssessment {
  const r = (raw ?? {}) as Record<string, unknown>
  // 13-item checklist + go-live report fields. Absent on
  // older backends — the page renders score + dimensions only.
  const checklistRaw = Array.isArray(r.checklist) ? r.checklist : []
  const checklist: ReadinessChecklistItem[] = checklistRaw.map((item) => {
    const c = (item ?? {}) as Record<string, unknown>
    return { item: str(c.item), status: str(c.status), detail: str(c.detail) }
  })
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    score: num(r.score),
    dimensions: normalizeReadinessDimensions(r.dimensions),
    assessedBy: str(r.assessedBy),
    assessedAt: str(r.assessedAt),
    checklist,
    openRisks: strArray(r.openRisks),
    requiredApprovals: strArray(r.requiredApprovals),
    nextActions: strArray(r.nextActions),
    goLiveRecommendation: nullableStr(r.goLiveRecommendation),
    disclaimer: nullableStr(r.disclaimer),
  }
}

/** one per-risk record from GET /api/v1/risk-items. */
export function normalizeRiskItem(raw: unknown): RiskItem {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    assessmentId: typeof r.assessmentId === 'number' ? r.assessmentId : null,
    riskId: str(r.riskId),
    category: str(r.category),
    description: str(r.description),
    severity: str(r.severity),
    probability: str(r.probability),
    businessImpact: str(r.businessImpact),
    evidence: str(r.evidence),
    mitigation: str(r.mitigation),
    owner: str(r.owner),
    status: str(r.status),
  }
}

export async function listRiskItems(applicationName?: string): Promise<RiskItem[]> {
  const query =
    applicationName && applicationName.trim().length > 0
      ? `?applicationName=${encodeURIComponent(applicationName)}&size=100`
      : '?size=100'
  const { data } = await api.get<unknown>(`/v1/risk-items${query}`)
  return pageContent<unknown>(data).map((item) => normalizeRiskItem(item))
}

export async function runDataMigration(applicationName: string): Promise<AgentRun> {
  const { data } = await api.post<unknown>('/v1/agents/data-migration/run', { applicationName })
  return normalizeAgentRun(data)
}

export async function runApiModernization(applicationName: string): Promise<AgentRun> {
  const { data } = await api.post<unknown>('/v1/agents/api-modernization/run', { applicationName })
  return normalizeAgentRun(data)
}

export async function runTestingAgent(applicationName: string): Promise<AgentRun> {
  const { data } = await api.post<unknown>('/v1/agents/testing/run', { applicationName })
  return normalizeAgentRun(data)
}

export async function runRiskAssessment(applicationName: string): Promise<AgentRun> {
  const { data } = await api.post<unknown>('/v1/agents/risk/run', { applicationName })
  return normalizeAgentRun(data)
}

/** Blank or omitted applicationName assesses all applications. */
export async function runReadiness(applicationName?: string): Promise<AgentRun> {
  const body =
    applicationName && applicationName.trim().length > 0 ? { applicationName } : {}
  const { data } = await api.post<unknown>('/v1/agents/readiness/run', body)
  return normalizeAgentRun(data)
}

export async function listAgentRuns(): Promise<AgentRun[]> {
  const { data } = await api.get<unknown>('/v1/agents/runs?size=100')
  return pageContent<unknown>(data).map((item) => normalizeAgentRun(item))
}

export async function listMigrationMappings(): Promise<MigrationMapping[]> {
  const { data } = await api.get<unknown>('/v1/migration/mappings?size=100')
  return pageContent<unknown>(data).map((item) => normalizeMigrationMapping(item))
}

export async function approveMigrationMapping(id: number): Promise<MigrationMapping> {
  const { data } = await api.post<unknown>(`/v1/migration/mappings/${id}/approve`)
  return normalizeMigrationMapping(data)
}

export async function rejectMigrationMapping(id: number, reason: string): Promise<MigrationMapping> {
  const { data } = await api.post<unknown>(`/v1/migration/mappings/${id}/reject`, { reason })
  return normalizeMigrationMapping(data)
}

export async function listApiPlans(): Promise<ApiPlan[]> {
  const { data } = await api.get<unknown>('/v1/api-plans?size=100')
  return pageContent<unknown>(data).map((item) => normalizeApiPlan(item))
}

export async function approveApiPlan(id: number): Promise<ApiPlan> {
  const { data } = await api.post<unknown>(`/v1/api-plans/${id}/approve`)
  return normalizeApiPlan(data)
}

export async function rejectApiPlan(id: number, reason: string): Promise<ApiPlan> {
  const { data } = await api.post<unknown>(`/v1/api-plans/${id}/reject`, { reason })
  return normalizeApiPlan(data)
}

export async function listTestCases(): Promise<TestCase[]> {
  const { data } = await api.get<unknown>('/v1/test-cases?size=100')
  return pageContent<unknown>(data).map((item) => normalizeTestCase(item))
}

export async function approveTestCase(id: number): Promise<TestCase> {
  const { data } = await api.post<unknown>(`/v1/test-cases/${id}/approve`)
  return normalizeTestCase(data)
}

export async function rejectTestCase(id: number, reason: string): Promise<TestCase> {
  const { data } = await api.post<unknown>(`/v1/test-cases/${id}/reject`, { reason })
  return normalizeTestCase(data)
}

export async function listRisks(): Promise<RiskAssessment[]> {
  const { data } = await api.get<unknown>('/v1/risks?size=100')
  return pageContent<unknown>(data).map((item) => normalizeRiskAssessment(item))
}

export async function listReadiness(): Promise<ReadinessAssessment[]> {
  const { data } = await api.get<unknown>('/v1/readiness?size=100')
  return pageContent<unknown>(data).map((item) => normalizeReadinessAssessment(item))
}

/* ------------------------------------------------------------------ */
/* approval workflow hardening: multi-approver chains,       */
/* escalation of stale items, decision history, and delegation.        */
/* An item stays PENDING until the required number of DISTINCT         */
/* approvers have approved; a rejection closes it immediately.         */
/* ------------------------------------------------------------------ */

export function normalizeApprovalQueueItem(raw: unknown): ApprovalQueueItem {
  const r = (raw ?? {}) as Record<string, unknown>
  const age = typeof r.ageDays === 'number' && Number.isFinite(r.ageDays) ? r.ageDays : undefined
  // Live backend shape: NO summary field — the
  // title is the description. The old code rendered item.summary, so the
  // page always showed "—". Keep a summary only when the backend sends one.
  return {
    targetType: str(r.targetType),
    targetId: num(r.targetId),
    applicationName: str(r.applicationName) || str(r.targetName),
    title: str(r.title),
    summary: typeof r.summary === 'string' && r.summary ? r.summary : undefined,
    status: str(r.status) || 'PENDING',
    createdAt: str(r.createdAt),
    approvalsReceived: num(r.approvalsReceived),
    approvalsRequired: num(r.approvalsRequired),
    decidedBy: strArray(r.decidedBy),
    ageDays: age,
    escalated: r.escalated === true,
  }
}

export function normalizeApprovalDecision(raw: unknown): ApprovalDecision {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    targetType: str(r.targetType),
    targetId: num(r.targetId),
    decidedBy: str(r.decidedBy),
    decision: str(r.decision),
    reason: typeof r.reason === 'string' ? r.reason : null,
    decidedAt: str(r.decidedAt),
  }
}

export function normalizeApprovalDelegation(raw: unknown): ApprovalDelegation {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    delegator: str(r.delegator),
    delegate: str(r.delegate),
    targetType: typeof r.targetType === 'string' ? r.targetType : null,
    active: r.active === true,
    expiresAt: str(r.expiresAt),
    createdAt: str(r.createdAt),
  }
}

export async function listPendingApprovals(): Promise<ApprovalQueueItem[]> {
  const { data } = await api.get<unknown>('/v1/approvals/pending?size=100')
  return pageContent<unknown>(data).map((item) => normalizeApprovalQueueItem(item))
}

export async function listEscalatedApprovals(): Promise<ApprovalQueueItem[]> {
  const { data } = await api.get<unknown>('/v1/approvals/escalated?size=100')
  return pageContent<unknown>(data).map((item) => normalizeApprovalQueueItem(item))
}

export async function getApprovalDecisions(
  targetType: string,
  targetId: number,
): Promise<ApprovalDecision[]> {
  const { data } = await api.get<unknown>(`/v1/approvals/${targetType}/${targetId}/decisions?size=100`)
  return pageContent<unknown>(data).map((item) => normalizeApprovalDecision(item))
}

export async function listDelegations(): Promise<ApprovalDelegation[]> {
  const { data } = await api.get<unknown>('/v1/approvals/delegations?size=100')
  return pageContent<unknown>(data).map((item) => normalizeApprovalDelegation(item))
}

export async function createDelegation(payload: {
  delegator: string
  delegate: string
  targetType: string | null
  expiresAt: string
}): Promise<ApprovalDelegation> {
  const { data } = await api.post<unknown>('/v1/approvals/delegations', payload)
  return normalizeApprovalDelegation(data)
}

export async function deleteDelegation(id: number): Promise<void> {
  await api.delete(`/v1/approvals/delegations/${id}`)
}

/* ------------------------------------------------------------------ */
/* Business Analysis Agent: the ninth of the */
/* nine-agent architecture. Explains a business workflow from the       */
/* knowledge base — ordered steps, lifecycle states, quoted business    */
/* rules — with citations and a documented-vs-assumed labelling of      */
/* every statement. Live backend shape: each     */
/* step/lifecycle/rule/gap is {text, label, chunkId, documentId,        */
/* documentTitle, source}; citations live inline on the statements,    */
/* not as a top-level list; gaps are the assumed items; the run         */
/* endpoint returns an AgentRunResponse whose findings carry the        */
/* analysisId — runBusinessAnalysis fetches the full analysis. The      */
/* normaliser still tolerates rules as a JSON string, a plain           */
/* `assumptions` list, and an explicit `documentedVsAssumed` list.      */
/* ------------------------------------------------------------------ */

/** One labelled statement from a source document, as the live backend ships
 * it: {text, label, chunkId, documentId, documentTitle, source}. A plain
 * string is treated as a documented statement; `rule`/`statement` spellings
 * are tolerated for older payloads. */
export function normalizeBusinessStatement(raw: unknown): BusinessStatement {
  if (typeof raw === 'string') {
    return { text: raw, label: 'documented', chunkId: 0, documentId: 0, documentTitle: '', source: '' }
  }
  const r = (raw ?? {}) as Record<string, unknown>
  const label = str(r.label).toLowerCase()
  return {
    text: str(r.text) || str(r.statement) || str(r.rule),
    label: (label === 'assumed' ? 'assumed' : 'documented') as BusinessStatement['label'],
    chunkId: num(r.chunkId),
    documentId: num(r.documentId),
    documentTitle: str(r.documentTitle),
    source: str(r.source),
  }
}

/** A business rule is one labelled statement — same shape as a step. */
export const normalizeBusinessRule = normalizeBusinessStatement

function parseStatements(raw: unknown): BusinessStatement[] {
  if (typeof raw === 'string') {
    try {
      const parsed = JSON.parse(raw) as unknown
      return Array.isArray(parsed) ? parsed.map((item) => normalizeBusinessStatement(item)) : []
    } catch {
      return []
    }
  }
  return Array.isArray(raw) ? raw.map((item) => normalizeBusinessStatement(item)) : []
}

function normalizeDocumentedVsAssumed(raw: unknown, assumptionsRaw: unknown): DocumentedVsAssumedItem[] {
  if (Array.isArray(raw)) {
    return raw.map((item) => {
      if (typeof item === 'string') return { statement: item, label: 'documented' as const }
      const entry = (item ?? {}) as Record<string, unknown>
      const label = str(entry.label).toLowerCase()
      return {
        statement: str(entry.statement) || str(entry.text),
        label: (label === 'assumed' ? 'assumed' : 'documented') as DocumentedVsAssumedItem['label'],
      }
    })
  }
  // Plain `assumptions: string[]` shape — every entry is an assumed gap.
  return strArray(assumptionsRaw).map((statement) => ({ statement, label: 'assumed' as const }))
}

export function normalizeBusinessAnalysis(raw: unknown): BusinessAnalysis {
  const r = (raw ?? {}) as Record<string, unknown>
  const workflowSteps = parseStatements(r.workflowSteps)
  const lifecycleStates = parseStatements(r.lifecycleStates)
  const businessRules = parseStatements(r.businessRules)
  const gaps = parseStatements(r.gaps)
  const all = [...workflowSteps, ...lifecycleStates, ...businessRules, ...gaps]
  // Citations: the backend ships them inline on each statement, not as a
  // top-level list — derive one citation per distinct grounded chunk.
  const seenChunks = new Set<number>()
  const derivedCitations: KnowledgeCitation[] = []
  for (const item of all) {
    if (item.chunkId > 0 && !seenChunks.has(item.chunkId)) {
      seenChunks.add(item.chunkId)
      derivedCitations.push({
        chunkId: item.chunkId,
        documentId: item.documentId,
        documentTitle: item.documentTitle,
        source: item.source,
        excerpt: item.text,
        score: 0,
      })
    }
  }
  const topCitations = Array.isArray(r.citations)
    ? r.citations.map((c) => normalizeCitation(c))
    : []
  // Documented/assumed: prefer an explicit backend list when present,
  // otherwise derive it from the statements' own labels (gaps are assumed).
  const explicit = Array.isArray(r.documentedVsAssumed) && r.documentedVsAssumed.length > 0
    ? normalizeDocumentedVsAssumed(r.documentedVsAssumed, undefined)
    : []
  const derived = all.map((item) => ({ statement: item.text, label: item.label }))
  const assumed = strArray(r.assumptions).map((statement) => ({
    statement,
    label: 'assumed' as const,
  }))
  return {
    id: num(r.id),
    applicationName: str(r.applicationName) || str(r.targetName),
    topic: str(r.topic),
    status: str(r.status),
    workflowSteps,
    lifecycleStates,
    businessRules,
    gaps,
    citations: topCitations.length > 0 ? topCitations : derivedCitations,
    confidence: num(r.confidence),
    documentedVsAssumed: explicit.length > 0 ? explicit : [...derived, ...assumed],
    createdAt: str(r.createdAt) || str(r.analysedAt),
  }
}

/** Readable message for Business Analysis failures: 400 = bad topic, 404 = unknown app. */
export function businessAnalysisErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.response?.status === 400) {
      return 'Topic is required — enter a topic of up to 500 characters.'
    }
    if (error.response?.status === 404) {
      return 'Unknown application — pick one from the inventory.'
    }
    if (error.response?.status === 403) {
      return 'Your role cannot run the Business Analysis Agent.'
    }
    if (!error.response) {
      return 'Cannot reach the server. Check that the backend is running.'
    }
    const data = error.response.data as { message?: string } | undefined
    if (data?.message) return data.message
    return `Request failed (${error.response.status}). Please try again.`
  }
  return 'An unexpected error occurred. Please try again.'
}

export async function runBusinessAnalysis(
  applicationName: string,
  topic: string,
): Promise<BusinessAnalysis> {
  const { data } = await api.post<unknown>('/v1/agents/business-analysis/run', {
    applicationName,
    topic,
  })
  // The run endpoint returns an AgentRunResponse, not the analysis itself —
  // the analysis id lives in findings.analysisId; fetch the full analysis
  // so the caller gets steps, rules and citations, not an empty shell.
  const run = (data ?? {}) as Record<string, unknown>
  const findings = (run.findings ?? {}) as Record<string, unknown>
  const analysisId = num(findings.analysisId)
  if (analysisId > 0) return getBusinessAnalysis(analysisId)
  return normalizeBusinessAnalysis(data)
}

export async function listBusinessAnalyses(): Promise<BusinessAnalysis[]> {
  const { data } = await api.get<unknown>('/v1/business-analyses?size=100')
  return pageContent<unknown>(data).map((item) => normalizeBusinessAnalysis(item))
}

export async function getBusinessAnalysis(id: number): Promise<BusinessAnalysis> {
  const { data } = await api.get<unknown>(`/v1/business-analyses/${id}`)
  return normalizeBusinessAnalysis(data)
}

/* ------------------------------------------------------------------ */
/* Audit History. GET /api/v1/audit returns a Spring */
/* PagedModel of {id, username, action, details, createdAt}. Access is  */
/* restricted server-side to ADMINISTRATOR and COMPLIANCE_OFFICER, so  */
/* other roles get a 403 here — shown as a plain message, not a crash.  */
/* ------------------------------------------------------------------ */

export function normalizeAuditEvent(raw: unknown): AuditEvent {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    username: str(r.username),
    action: str(r.action),
    details: str(r.details),
    createdAt: str(r.createdAt),
  }
}

export async function listAuditEvents(): Promise<AuditEvent[]> {
  const { data } = await api.get<unknown>('/v1/audit?size=100')
  return pageContent<unknown>(data).map((item) => normalizeAuditEvent(item))
}

/** Result of re-computing the tamper-evident audit hash chain. */
export interface AuditChainVerification {
  intact: boolean
  chainedRows: number
  legacyRows: number
  firstBrokenId: number | null
  headMatches: boolean
  message: string
}

export async function verifyAuditChain(): Promise<AuditChainVerification> {
  const { data } = await api.get<AuditChainVerification>('/v1/audit/verify')
  return data
}

export default api
