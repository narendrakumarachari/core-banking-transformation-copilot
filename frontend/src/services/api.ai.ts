import axios from 'axios'
import { installAuth } from './authInterceptors'

/**
 * Client for the AI capabilities: the copilot flow, requirement
 * analysis, mapping inference, test generation, regulatory checks, risk
 * insight, AI status/usage/evaluation (core-banking-service), data quality
 * (data-quality-service) and notifications (notification-service). All calls
 * go through the API gateway.
 */
const baseURL = (import.meta.env.VITE_API_URL as string | undefined) || '/api'
const aiApi = axios.create({ baseURL, timeout: 120000, headers: { 'Content-Type': 'application/json' } })
installAuth(aiApi)

export function aiErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string } | undefined
    if (data?.message) return data.message
    if (error.response?.status === 403) return 'Your role is not allowed to do this.'
    if (!error.response) return 'Cannot reach the API gateway. Is the platform running?'
    return `${fallback} (HTTP ${error.response.status})`
  }
  return fallback
}

export interface Provenance {
  generatedBy: 'LLM' | 'RULE_ENGINE' | string
  provider: string
  model: string
  version: string
  label?: string
}

export interface CopilotStep {
  key: string
  title: string
  status: 'DONE' | 'SKIPPED' | 'FAILED' | 'PENDING' | string
  generatedBy: string
  provenance: string
  durationMs: number
  summary: string
  data: unknown
}

export interface CopilotRun {
  id: number
  title: string
  traceId: string
  requestedBy: string
  requestedAt: string
  durationMs: number
  aiSteps: number
  ruleSteps: number
  requirementAnalysisId: number
  steps: CopilotStep[]
}

export interface DecisionOutcome {
  finalStatus: string
  approvalsReceived: number
  approvalsRequired: number
  decidedBy: string[]
}

export interface AiStatus {
  provider: string
  activeModel: string
  modelChain: string[]
  aiReasoningAvailable: boolean
  note: string
}

export interface NotificationItem {
  id: number
  eventType: string
  title: string
  message: string
  link: string | null
  severity: 'INFO' | 'ACTION' | 'WARN' | string
  createdAt: string
  read: boolean
  audience: string
}

export const runCopilot = async (title: string, text: string) =>
  (await aiApi.post<CopilotRun>('/v1/copilot/run', { title, text })).data
export const listCopilotRuns = async () => (await aiApi.get<CopilotRun[]>('/v1/copilot/runs')).data
export const decideRequirement = async (id: number, decision: 'approved' | 'rejected', reason?: string) =>
  (await aiApi.post<DecisionOutcome>(`/v1/requirements/${id}/decision`, { decision, reason })).data

export const inferMappings = async (body: {
  table: string
  applicationName?: string
  persist?: boolean
  fields: { name: string; type: string; nullable: boolean; sample?: string }[]
}) => (await aiApi.post('/v1/migration/infer', body)).data
export const generateTests = async (body: { requirementRef: string; text: string; application?: string; persist?: boolean }) =>
  (await aiApi.post('/v1/testing/generate', body)).data
export const regulatoryCatalog = async () => (await aiApi.get('/v1/regulatory/catalog')).data
export const regulatoryCheck = async (text: string) => (await aiApi.post('/v1/regulatory/check', { text })).data
export const riskInsight = async (app: string) => (await aiApi.get(`/v1/risks/insight/${encodeURIComponent(app)}`)).data
export const contractDiff = async (body: unknown) => (await aiApi.post('/v1/integration/contract-diff', body)).data
export const extractRules = async (documentId: number) => (await aiApi.get(`/v1/knowledge/documents/${documentId}/rules`)).data

export const aiStatus = async () => (await aiApi.get<AiStatus>('/v1/ai/status')).data
export const aiUsage = async () => (await aiApi.get('/v1/admin/ai-usage')).data
export const runEvaluation = async (confirmLlmCost: boolean) =>
  (await aiApi.post(`/v1/admin/eval/run?confirmLlmCost=${confirmLlmCost}`)).data
export const evaluationHistory = async () => (await aiApi.get('/v1/admin/eval/history')).data

export const dqSummary = async () => (await aiApi.get('/v1/data-quality/summary')).data
export const dqProfile = async () => (await aiApi.get('/v1/data-quality/profile')).data
export const dqReprofile = async () => (await aiApi.post('/v1/data-quality/profile')).data
export const dqDryRun = async () => (await aiApi.post('/v1/data-quality/dry-run')).data
export const dqDualRun = async (days = 31) => (await aiApi.post(`/v1/data-quality/dual-run?days=${days}`)).data
export const dqLineage = async () => (await aiApi.get('/v1/data-quality/lineage')).data

export const myNotifications = async () =>
  (await aiApi.get<{ unread: number; items: NotificationItem[] }>('/v1/notifications')).data
export const markNotificationRead = async (id: number) => aiApi.post(`/v1/notifications/${id}/read`)
export const markAllNotificationsRead = async () => aiApi.post('/v1/notifications/read-all')

export const platformHealth = async () => (await axios.get('/gateway/health', { timeout: 10000 })).data

/** A business-value KPI measured from recorded platform activity. */
export interface MeasuredKpi {
  key: string
  label: string
  value: number | null
  unit: string
  sample: number
  source: string
  note: string
}

export async function getValueMetrics(): Promise<MeasuredKpi[]> {
  const { data } = await aiApi.get<MeasuredKpi[]>('/v1/value/metrics')
  return data
}
