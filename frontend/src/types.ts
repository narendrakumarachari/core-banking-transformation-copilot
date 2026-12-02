/** Shared ICBTC frontend types. All money/percentages are numbers, never strings. */

export interface AuthUser {
  username: string
  role: string
}

export interface LoginResponse {
  token: string
  username: string
  role: string
  expiresIn: number
}

export interface LoginRequest {
  username: string
  password: string
}

export interface MigrationProgressPoint {
  label: string
  completedPct: number
}

/** Live counts of inventoried applications per risk level.
 * Backend shape: {low, medium, high} — see DashboardService. */
export interface RiskDistribution {
  low: number
  medium: number
  high: number
}

export type KpiSource = 'live' | 'synthetic'

export interface ActivityItem {
  id: string
  title: string
  description: string
  timestamp: string
  agent: string
}

export type AlertSeverity = 'critical' | 'high' | 'medium' | 'low' | 'info'

export interface AlertItem {
  id: string
  severity: AlertSeverity
  message: string
}

export interface DashboardSummary {
  totalApplications: number
  applicationsAnalyzed: number
  applicationsInModernization: number
  migrationCompletionPct: number
  highRiskApplications: number
  pendingApprovals: number
  dataMigrationProgressPct: number
  testPassRatePct: number
  openCriticalDefects: number
  readinessPct: number
  migrationProgress: MigrationProgressPoint[]
  recentActivities: ActivityItem[]
  alerts: AlertItem[]
  /** Present only when the backend reports it. */
  riskDistribution?: RiskDistribution
  /** Per-KPI source labels keyed by the BACKEND field names
   * (totalLegacyApplications, overallReadinessPct, …). Present only
   * when the backend reports it; absent means "unknown", never a lie. */
  sources?: Record<string, KpiSource>
}

/** Runtime system information: GET /api/v1/system/info
 * returns {provider, model, version} — provider is the configured LLM
 * provider id ("mock" or "gemini"), model its model id. */
export interface SystemInfo {
  provider: string
  model: string
  version: string
}

export type ApplicationStatus =
  | 'LEGACY'
  | 'ANALYZED'
  | 'IN_MODERNIZATION'
  | 'MODERNIZED'
  | 'RETIRED'
  | string

export type RiskLevel = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | string

export interface Application {
  id: string
  name: string
  code: string
  type: string
  domain: string
  status: ApplicationStatus
  riskLevel: RiskLevel
  modernizationStrategy: string
  migrationProgressPct: number
  owner: string
}

/** core banking domain (live data from /api/v1). */

/** Live KYC enum (Customer.java): NOT_STARTED,
 * IN_PROGRESS, VERIFIED, FAILED. Transitions: NOT_STARTED → IN_PROGRESS
 * → VERIFIED | FAILED, FAILED → IN_PROGRESS, VERIFIED terminal. There
 * is NO PENDING and NO REJECTED — the frontend previously offered those
 * two, and the backend rejects them. */
export type KycStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'VERIFIED' | 'FAILED' | string

export interface BankingCustomer {
  id: number
  customerNumber: string
  firstName: string
  lastName: string
  fullName: string
  email: string
  phone: string
  dateOfBirth: string | null
  address: string
  type: string
  status: string
  createdAt: string
  /** KYC status, set via POST /v1/customers/{id}/kyc. */
  kycStatus?: KycStatus | null
}

export interface BankingAccount {
  id: number
  accountNumber: string
  customerId: number
  customerName: string
  type: string
  currency: string
  balance: number
  status: string
  openedAt: string
  /** funds available to spend — ledger balance minus holds. */
  availableBalance?: number | null
}

export interface BankingTransaction {
  id: number
  transactionRef: string
  accountId: number
  accountNumber: string
  type: string
  amount: number
  currency: string
  description: string
  status: string
  relatedAccountNumber: string | null
  createdAt: string
  /** explicit debit/credit account pair for a transfer. */
  debitAccountNumber?: string | null
  creditAccountNumber?: string | null
}

export interface BankingLoan {
  id: number
  loanNumber: string
  customerId: number
  customerName: string
  accountId: number | null
  accountNumber: string | null
  type: string
  principalAmount: number
  interestRateAnnualPct: number
  termMonths: number
  outstandingBalance: number
  status: string
  disbursedAt: string
  /** equated monthly instalment and repayment state. */
  emi?: number | null
  repaymentStatus?: string | null
}

export interface BankingSummary {
  totalCustomers: number
  totalAccounts: number
  totalActiveBalances: number
  totalLoans: number
  totalActiveLoanOutstanding: number
  totalTransactions: number
}

/** Knowledge Assistant + RAG (live data from /api/v1/knowledge). */

export interface KnowledgeDocument {
  id: number
  title: string
  source: string
  content: string
  createdAt: string
}

export interface KnowledgeCitation {
  chunkId: number
  documentId: number
  documentTitle: string
  source: string
  excerpt: string
  score: number
}

export interface KnowledgeAnswer {
  answer: string
  citations: KnowledgeCitation[]
  confidence: number
  provider: string
  model: string
  disclaimer: string
  /** deterministic faithfulness check of the answer against its sources. */
  grounding?: { faithfulness: number; unsupportedSentences: string[]; grounded: boolean; retrievedChunks: number; citedChunks: number } | null
}

/** first AI agents: Legacy Code Analysis + Modernization Recommendations. */

/** one file/line evidence reference from a legacy finding. */
export interface LegacyEvidenceItem {
  file: string
  line: number
  excerpt: string
}

/** dependency graph — nodes are code units, edges are "uses" links. */
export interface DependencyGraph {
  nodes: { id: string; label: string; type: string }[]
  edges: { from: string; to: string }[]
}

export interface LegacyAnalysisFindings {
  /** Live backend shape: a LIST of languages —
   * there is no `language` string in the response. */
  languages: string[]
  totalLines: number
  patterns: string[]
  businessRules: string[]
  dependencies: string[]
  /** Backend clamps the score to 1–10 (not /100). */
  complexityScore: number
  complexityExplanation?: string
  sampleCount?: number
  riskFlags: string[]
  /** dependency diagram data and file/line evidence. */
  dependencyGraph?: DependencyGraph | null
  evidence?: LegacyEvidenceItem[]
}

export interface AgentRun {
  id: number
  agentType: string
  targetName: string
  status: string
  summary: string
  findings: LegacyAnalysisFindings
  /** The raw findings payload (object, or a JSON string parsed), for agents
   * whose findings are not the legacy-analysis shape. */
  findingsJson: Record<string, unknown>
  requestedBy: string
  startedAt: string
  completedAt: string
}

export type RecommendationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | string

export interface Recommendation {
  id: number
  applicationName: string
  agentType: string
  strategy: string
  rationale: string
  evidence: string[]
  effort: string
  confidence: number
  status: RecommendationStatus
  requestedBy: string
  reviewedBy: string | null
  reviewReason: string | null
  createdAt: string
  reviewedAt: string | null
  /** multi-approver workflow: how many distinct approvers have
   * approved so far, and how many are required before the item is decided. */
  approvalsReceived?: number
  approvalsRequired?: number
  /** benefits / risks / dependencies as separate fields,
   * and the estimate disclaimer ("not a validated commitment"). All six
   * strategies (incl. REPLACE and RETIRE) are reachable. */
  benefits?: string[]
  risks?: string[]
  dependencies?: string[]
  estimateDisclaimer?: string | null
}

/** remaining AI agents: Data Migration, API Modernization,
 * Testing, Risk Assessment, Readiness. Reviewable items share a
 * PENDING → APPROVED / REJECTED lifecycle; risks and readiness are
 * read-only assessments. */

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | string

export interface FieldMapping {
  sourceField: string
  targetEntity: string
  targetField: string
  transformation: string
  confidence: number
}

/** a mapping may be AI_SUGGESTED or NEEDS_CLARIFICATION
 * in addition to the PENDING / APPROVED / REJECTED lifecycle. */
export type MigrationMappingStatus =
  | 'AI_SUGGESTED'
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'NEEDS_CLARIFICATION'
  | string

export interface MigrationMapping {
  id: number
  applicationName: string
  sourceField: string
  targetEntity: string
  targetField: string
  transformation: string
  confidence: number
  status: MigrationMappingStatus
  reviewedBy: string | null
  reviewedAt: string | null
  reviewReason: string | null
  /** multi-approver workflow (see Recommendation). */
  approvalsReceived?: number
  approvalsRequired?: number
  /** source/target data types, the AI's explanation, and
   * the validation status (UNVALIDATED | VALID | NEEDS_CLARIFICATION). */
  sourceType?: string | null
  targetType?: string | null
  aiExplanation?: string | null
  validationStatus?: string | null
}

export interface ApiPlan {
  id: number
  applicationName: string
  legacyInterface: string
  httpMethod: string
  restPath: string
  description: string
  status: ReviewStatus
  reviewedBy: string | null
  reviewedAt: string | null
  reviewReason: string | null
  /** multi-approver workflow (see Recommendation). */
  approvalsReceived?: number
  approvalsRequired?: number
  /** generated OpenAPI spec and Spring Boot templates,
   * plus backward-compatibility and versioning notes (nullable). */
  openApiSpec?: string | null
  controllerTemplate?: string | null
  dtoTemplate?: string | null
  serviceInterfaceTemplate?: string | null
  backwardCompatNotes?: string | null
  versioningNotes?: string | null
}

export interface TestCase {
  id: number
  applicationName: string
  name: string
  category: string
  steps: string[]
  expectedResult: string
  status: ReviewStatus
  reviewedBy: string | null
  reviewedAt: string | null
  reviewReason: string | null
  /** multi-approver workflow (see Recommendation). */
  approvalsReceived?: number
  approvalsRequired?: number
  /** generated templates and traceability. Categories now
   * include FUNCTIONAL, NEGATIVE, BOUNDARY, INTEGRATION, REGRESSION,
   * DATA_MIGRATION, API, PERFORMANCE, SECURITY (plus UNIT). */
  junitTemplate?: string | null
  apiAutomationTemplate?: string | null
  sqlValidationQuery?: string | null
  requirementRef?: string | null
  coverageNote?: string | null
}

/** One scored risk factor, exactly as the live backend ships it
 *: {factor, points}. */
export interface RiskFactor {
  factor: string
  points?: number
}

/** one per-risk record — all 10 fields. The aggregate
 * RiskAssessment (score/level/factors) is unchanged; these are the
 * individual risks behind it, from GET /api/v1/risk-items. */
export type RiskItemSeverity = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | string
export type RiskItemStatus = 'OPEN' | 'MITIGATING' | 'RESOLVED' | string

export interface RiskItem {
  id: number
  assessmentId: number | null
  riskId: string
  category: string
  description: string
  severity: RiskItemSeverity
  probability: string
  businessImpact: string
  evidence: string
  mitigation: string
  owner: string
  status: RiskItemStatus
}

export interface RiskAssessment {
  id: number
  applicationName: string
  score: number
  level: 'LOW' | 'MEDIUM' | 'HIGH' | string
  factors: RiskFactor[]
  mitigations: string[]
  assessedBy: string
  assessedAt: string
}

export interface ReadinessDimensions {
  /** Live backend keys — NOT code/risk/migration/
   * testing/decisions, which the old normaliser read (all 0). */
  codeAnalysability: number
  riskInverted: number
  dataMigration: number
  testReadiness: number
  recommendationDecided: number
  weights?: {
    codeAnalysability: number
    riskInverted: number
    dataMigration: number
    testReadiness: number
    recommendationDecided: number
  }
}

export interface ReadinessAssessment {
  id: number
  applicationName: string
  score: number
  dimensions: ReadinessDimensions
  assessedBy: string
  assessedAt: string
  /** 13-item checklist, open risks, required approvals,
   * next actions and the go-live recommendation. The disclaimer is the
   * fixed sentence: "A go-live recommendation is never production
   * authorization." */
  checklist?: ReadinessChecklistItem[]
  openRisks?: string[]
  requiredApprovals?: string[]
  nextActions?: string[]
  goLiveRecommendation?: string | null
  disclaimer?: string | null
}

/** One item of the 13-item readiness checklist. */
export interface ReadinessChecklistItem {
  item: string
  status: 'COMPLETED' | 'PENDING' | 'FAILED' | string
  detail: string
}

/** One application's score inside a readiness run's findings. */
export interface ReadinessAssessmentResult {
  applicationName: string
  score: number
  dimensions: ReadinessDimensions
}

/** approval workflow hardening: multi-approver chains,
 * escalation of stale items, decision history, and delegation. */

export type ApprovalTargetType =
  | 'RECOMMENDATION'
  | 'MIGRATION_MAPPING'
  | 'API_PLAN'
  | 'TEST_CASE'
  | string

export interface ApprovalQueueItem {
  targetType: ApprovalTargetType
  targetId: number
  applicationName: string
  title: string
  /** The live backend sends NO summary field —
   * the title is the description. Kept optional so a future backend
   * summary still renders. */
  summary?: string
  status: ReviewStatus
  createdAt: string
  approvalsReceived: number
  approvalsRequired: number
  decidedBy: string[]
  /** Present on escalated items only. */
  ageDays?: number
  escalated?: boolean
}

export interface ApprovalDecision {
  id: number
  targetType: ApprovalTargetType
  targetId: number
  decidedBy: string
  decision: 'APPROVED' | 'REJECTED' | string
  reason: string | null
  decidedAt: string
}

export interface ApprovalDelegation {
  id: number
  delegator: string
  delegate: string
  /** Null means the delegation applies to all item types. */
  targetType: ApprovalTargetType | null
  active: boolean
  expiresAt: string
  createdAt: string
}

/** Business Analysis Agent: the ninth of the nine-agent
 * architecture. Explains an application's business workflows from the
 * knowledge base — steps, lifecycle states, quoted business rules — with
 * citations, and labels every statement as documented (from a source
 * document) or assumed (a gap, not a fact). */

/** one audit history row from GET /api/v1/audit
 * ({id, username, action, details, createdAt}). */
export interface AuditEvent {
  id: number
  username: string
  action: string
  details: string
  createdAt: string
}

/** reconciliation report from GET /api/v1/banking/reconciliation.
 * Live shape: {accountsChecked, discrepancyCount,
 * totalDiscrepancy, discrepancies: [{accountId, accountNumber, balance,
 * transactionSum, difference}], note}. There is NO `balanced` /
 * totalDebits / totalCredits field in the live payload — those stay
 * optional so an older backend shape still renders. */
export interface ReconciliationDiscrepancy {
  accountId: number
  accountNumber: string
  balance: number
  transactionSum: number
  difference: number
}

export interface ReconciliationResult {
  balanced?: boolean
  totalDebits?: number
  totalCredits?: number
  difference?: number
  accountCount?: number
  transactionCount?: number
  accountsChecked?: number
  discrepancyCount?: number
  totalDiscrepancy?: number
  discrepancies?: (ReconciliationDiscrepancy | string)[]
  note?: string
  [key: string]: unknown
}

export interface BusinessStatement {
  /** One labelled statement from a source document; the quoted value (e.g.
   * "currently 3.25 percent") lives inside `text`. */
  text: string
  label: 'documented' | 'assumed'
  chunkId: number
  documentId: number
  documentTitle: string
  source: string
}

/** A business rule is one labelled statement from a source document. */
export type BusinessRule = BusinessStatement

export interface DocumentedVsAssumedItem {
  statement: string
  label: 'documented' | 'assumed'
}

export interface BusinessAnalysis {
  id: number
  applicationName: string
  topic: string
  status: string
  workflowSteps: BusinessStatement[]
  lifecycleStates: BusinessStatement[]
  businessRules: BusinessRule[]
  /** Gaps: topics the documents do not cover, labelled assumed. */
  gaps: BusinessStatement[]
  citations: KnowledgeCitation[]
  confidence: number
  /** Labelled statements; derived from the statements' own labels when the
   * backend ships no explicit list (it ships labels inline instead). */
  documentedVsAssumed: DocumentedVsAssumedItem[]
  createdAt: string
}

/** One menu entry. `hint` is the one-line, plain-English "what is this?" under the label. */
export interface NavItem {
  key: string
  label: string
  hint: string
  path: string
  isLive: boolean
}

/** A folder in the menu. Folders open and close; the one holding the current page starts open. */
export interface NavGroup {
  key: string
  label: string
  items: NavItem[]
}

const nav = (key: string, label: string, path: string, hint: string): NavItem => ({
  key,
  label,
  hint,
  path,
  isLive: true,
})

/** Always visible at the top of the menu: the four things most people need. */
export const NAV_TOP: NavItem[] = [
  nav('dashboard', 'Home', '/dashboard', 'Progress at a glance'),
  nav('copilot', 'AI Copilot', '/copilot', 'Describe a change, AI plans it'),
  nav('knowledge', 'Ask AI', '/knowledge', 'Ask questions, add documents'),
  nav('approvals', 'Approvals', '/approvals', 'Work waiting for your OK'),
]

/** Everything else, grouped by the step of the journey it belongs to. */
export const NAV_GROUPS: NavGroup[] = [
  {
    key: 'banking',
    label: 'Banking',
    items: [
      nav('customers', 'Customers', '/customers', 'People and companies who bank with us'),
      nav('accounts', 'Accounts', '/accounts', 'Balances and transactions'),
      nav('loans', 'Loans', '/loans', 'Money lent and repayments'),
    ],
  },
  {
    key: 'understand',
    label: 'Understand old systems',
    items: [
      nav('applications', 'Systems list', '/applications', 'Every old system we plan to move'),
      nav('legacy', 'Code check', '/legacy', 'AI reads old code and finds its rules'),
      nav('business-analysis', 'How it works', '/business-analysis', 'A process, in plain English'),
      nav('recommendations', 'Upgrade advice', '/recommendations', 'Best way to modernize each system'),
    ],
  },
  {
    key: 'move-data',
    label: 'Move the data',
    items: [
      nav('data-quality', 'Data health check', '/data-quality', 'Find bad or missing data'),
      nav('migration', 'Field matching', '/migration', 'Old field to new field'),
      nav('schemas', 'Compare databases', '/schemas', 'Old and new table layouts side by side'),
      nav('code-templates', 'Move scripts', '/code-templates', 'Ready-made code that copies the data'),
    ],
  },
  {
    key: 'build-test',
    label: 'Build and test',
    items: [
      nav('apis', 'New APIs', '/apis', 'Plans for the new system’s connections'),
      nav('testing', 'Test cases', '/testing', 'AI-written checks'),
      nav('validations', 'Test runs', '/validations', 'Run the checks and see pass or fail'),
    ],
  },
  {
    key: 'go-live',
    label: 'Ready to go live?',
    items: [
      nav('risk', 'Risks', '/risks', 'What could go wrong'),
      nav('readiness', 'Readiness score', '/readiness', 'How ready each system is'),
      nav('regulatory', 'Rules and contracts', '/regulatory', 'Laws and partner agreements'),
    ],
  },
  {
    key: 'admin',
    label: 'Admin',
    items: [
      nav('ai-center', 'AI health and cost', '/ai-center', 'Which AI is on, safety, spend'),
      nav('delegations', 'Stand-in approvers', '/delegations', 'Approves while you are away'),
      nav('audit', 'Activity log', '/module/audit', 'Who did what, and when'),
      nav('admin', 'Users and roles', '/module/admin', 'Who can see and do what'),
    ],
  },
]

/** Every menu entry as one flat list (top entries first, then each folder in order). */
export const NAV_ITEMS: NavItem[] = [...NAV_TOP, ...NAV_GROUPS.flatMap((g) => g.items)]
