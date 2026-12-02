import axios from 'axios'
import type {
  CodeTemplate,
  IncompatibleType,
  KnowledgeFeedback,
  PagedModel,
  ParsedSchema,
  SchemaComparison,
  SchemaField,
  SchemaFieldComparison,
  SchemaMatchType,
  SchemaTable,
  ValidationCaseResult,
  ValidationRun,
} from '../types.tools'
import type { KnowledgeDocument } from '../types'
import { installAuth } from './authInterceptors'

/**
 * API client — schema compare, migration code
 * templates, demo validations, knowledge-document upload + feedback.
 *
 * Built on its own axios instance (same base URL and JWT Bearer plumbing
 * as src/services/api.ts) because the upload calls send multipart
 * FormData: the shared instance defaults Content-Type to
 * application/json, which would break multipart boundary handling.
 * This instance sets no default Content-Type, so axios lets the browser
 * set `multipart/form-data` with its boundary for FormData bodies.
 */

const baseURL = import.meta.env.VITE_API_URL as string | undefined
const gapApi = axios.create({
  baseURL: baseURL && baseURL.length > 0 ? baseURL : '/api',
  timeout: 30000,
})

installAuth(gapApi)

export function toolsErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    if (error.response?.status === 404) return 'Not found — the backend may not have this yet.'
    if (!error.response) return 'Cannot reach the server. Check that the backend is running.'
    const data = error.response.data as { message?: string } | undefined
    if (data?.message) return data.message
    return `Request failed (${error.response.status}). Please try again.`
  }
  return fallback
}

function num(value: unknown): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : 0
}

function str(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function nullableStr(value: unknown): string | null {
  return typeof value === 'string' ? value : null
}

function strArray(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === 'string') : []
}

function pageContent<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[]
  const record = (data ?? {}) as Record<string, unknown>
  return Array.isArray(record.content) ? (record.content as T[]) : []
}

/* ------------------------------------------------------------------ */
/* Schema compare (M8).                                        */
/* POST /v1/schemas/parse (multipart `file`) -> {name, tables[]};      */
/* POST /v1/schemas/compare {legacySchema, modernSchema} -> comparison; */
/* GET /v1/schemas/comparisons (paged) + /{id}.                        */
/* ------------------------------------------------------------------ */

export function normalizeSchemaField(raw: unknown): SchemaField {
  const f = (raw ?? {}) as Record<string, unknown>
  return {
    name: str(f.name),
    type: str(f.type),
    nullable: f.nullable === true,
  }
}

export function normalizeSchemaTable(raw: unknown): SchemaTable {
  const t = (raw ?? {}) as Record<string, unknown>
  return {
    name: str(t.name),
    fields: Array.isArray(t.fields) ? t.fields.map((f) => normalizeSchemaField(f)) : [],
  }
}

export function normalizeParsedSchema(raw: unknown): ParsedSchema {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    name: str(r.name),
    tables: Array.isArray(r.tables) ? r.tables.map((t) => normalizeSchemaTable(t)) : [],
  }
}

const MATCH_TYPES: SchemaMatchType[] = [
  'EXACT',
  'TYPE_MISMATCH',
  'RENAMED',
  'MISSING_IN_MODERN',
  'MISSING_IN_LEGACY',
]

export function normalizeSchemaFieldComparison(raw: unknown): SchemaFieldComparison {
  const c = (raw ?? {}) as Record<string, unknown>
  const matchType = str(c.matchType)
  return {
    legacyField: nullableStr(c.legacyField),
    modernField: nullableStr(c.modernField),
    legacyType: nullableStr(c.legacyType),
    modernType: nullableStr(c.modernType),
    matchType: (MATCH_TYPES as string[]).includes(matchType)
      ? (matchType as SchemaMatchType)
      : 'EXACT',
    note: str(c.note),
  }
}

export function normalizeIncompatibleType(raw: unknown): IncompatibleType {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    field: str(r.field),
    legacyType: str(r.legacyType),
    modernType: str(r.modernType),
  }
}

export function normalizeSchemaComparison(raw: unknown): SchemaComparison {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    legacyName: str(r.legacyName),
    modernName: str(r.modernName),
    comparedAt: str(r.comparedAt),
    fieldComparisons: Array.isArray(r.fieldComparisons)
      ? r.fieldComparisons.map((c) => normalizeSchemaFieldComparison(c))
      : [],
    missingFields: strArray(r.missingFields),
    incompatibleTypes: Array.isArray(r.incompatibleTypes)
      ? r.incompatibleTypes.map((t) => normalizeIncompatibleType(t))
      : [],
    mandatoryFieldsMissing: strArray(r.mandatoryFieldsMissing),
    duplicateCandidates: strArray(r.duplicateCandidates),
    dataQualityIssues: strArray(r.dataQualityIssues),
    summary: str(r.summary),
  }
}

export type UploadProgress = (percent: number) => void

function progressHandler(onProgress?: UploadProgress) {
  if (!onProgress) return undefined
  return (event: { loaded: number; total?: number }) => {
    if (event.total && event.total > 0) {
      onProgress(Math.round((event.loaded / event.total) * 100))
    }
  }
}

export async function parseSchema(file: File, onProgress?: UploadProgress): Promise<ParsedSchema> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await gapApi.post<unknown>('/v1/schemas/parse', form, {
    onUploadProgress: progressHandler(onProgress),
  })
  return normalizeParsedSchema(data)
}

export async function compareSchemas(
  legacySchema: ParsedSchema,
  modernSchema: ParsedSchema,
): Promise<SchemaComparison> {
  const { data } = await gapApi.post<unknown>('/v1/schemas/compare', {
    legacySchema,
    modernSchema,
  })
  return normalizeSchemaComparison(data)
}

export async function listSchemaComparisons(): Promise<SchemaComparison[]> {
  const { data } = await gapApi.get<unknown>('/v1/schemas/comparisons?size=100')
  return pageContent<unknown>(data).map((item) => normalizeSchemaComparison(item))
}

export async function getSchemaComparison(id: number): Promise<SchemaComparison> {
  const { data } = await gapApi.get<unknown>(`/v1/schemas/comparisons/${id}`)
  return normalizeSchemaComparison(data)
}

/* ------------------------------------------------------------------ */
/* Migration code templates (M11).                             */
/* POST /v1/migration/code-templates {applicationName} -> template;    */
/* GET /v1/migration/code-templates/{applicationName} -> latest or 404.*/
/* ------------------------------------------------------------------ */

export function normalizeCodeTemplate(raw: unknown): CodeTemplate {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    applicationName: str(r.applicationName),
    mappingCount: num(r.mappingCount),
    usedApprovedOnly: r.usedApprovedOnly === true,
    sqlTemplate: str(r.sqlTemplate),
    javaMappingClass: str(r.javaMappingClass),
    validationRules: strArray(r.validationRules),
    reconciliationReport: str(r.reconciliationReport),
    generatedAt: str(r.generatedAt),
  }
}

export async function generateCodeTemplates(applicationName: string): Promise<CodeTemplate> {
  const { data } = await gapApi.post<unknown>('/v1/migration/code-templates', {
    applicationName,
  })
  return normalizeCodeTemplate(data)
}

export async function getLatestCodeTemplates(applicationName: string): Promise<CodeTemplate> {
  const { data } = await gapApi.get<unknown>(
    `/v1/migration/code-templates/${encodeURIComponent(applicationName)}`,
  )
  return normalizeCodeTemplate(data)
}

/* ------------------------------------------------------------------ */
/* Demo validations (M16 step 10).                             */
/* POST /v1/validations/run {applicationName} -> run with per-case     */
/* pass/fail; GET /v1/validations/runs (paged) + /{id}.                */
/* ------------------------------------------------------------------ */

export function normalizeValidationCaseResult(raw: unknown): ValidationCaseResult {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    testCaseId: num(r.testCaseId),
    name: str(r.name),
    category: str(r.category),
    passed: r.passed === true,
    expectedResult: str(r.expectedResult),
    actualResult: str(r.actualResult),
    detail: str(r.detail),
  }
}

export function normalizeValidationRun(raw: unknown): ValidationRun {
  const r = (raw ?? {}) as Record<string, unknown>
  const results = Array.isArray(r.results)
    ? r.results.map((c) => normalizeValidationCaseResult(c))
    : []
  return {
    id: num(r.id),
    applicationName: str(r.applicationName),
    runAt: str(r.runAt),
    results,
    passedCount:
      typeof r.passedCount === 'number' ? r.passedCount : results.filter((c) => c.passed).length,
    failedCount:
      typeof r.failedCount === 'number'
        ? r.failedCount
        : results.filter((c) => !c.passed).length,
    totalCount: typeof r.totalCount === 'number' ? r.totalCount : results.length,
  }
}

export async function runValidations(applicationName: string): Promise<ValidationRun> {
  const { data } = await gapApi.post<unknown>('/v1/validations/run', { applicationName })
  return normalizeValidationRun(data)
}

export async function listValidationRuns(): Promise<ValidationRun[]> {
  const { data } = await gapApi.get<unknown>('/v1/validations/runs?size=100')
  return pageContent<unknown>(data).map((item) => normalizeValidationRun(item))
}

export async function getValidationRun(id: number): Promise<ValidationRun> {
  const { data } = await gapApi.get<unknown>(`/v1/validations/runs/${id}`)
  return normalizeValidationRun(data)
}

/* ------------------------------------------------------------------ */
/* Knowledge document upload + feedback (B2/M3).               */
/* POST /v1/knowledge/documents/upload (multipart `file`, optional     */
/* `title`, `source`) -> KnowledgeDocument, same shape as the existing  */
/* POST /v1/knowledge/documents; POST /v1/knowledge/feedback           */
/* {askId, helpful, comment} -> feedback record.                       */
/* ------------------------------------------------------------------ */

export async function uploadKnowledgeDocument(
  file: File,
  opts: { title?: string; source?: string; onProgress?: UploadProgress } = {},
): Promise<KnowledgeDocument> {
  const form = new FormData()
  form.append('file', file)
  if (opts.title && opts.title.trim()) form.append('title', opts.title.trim())
  if (opts.source && opts.source.trim()) form.append('source', opts.source.trim())
  const { data } = await gapApi.post<KnowledgeDocument>('/v1/knowledge/documents/upload', form, {
    onUploadProgress: progressHandler(opts.onProgress),
  })
  return data
}

export function normalizeKnowledgeFeedback(raw: unknown): KnowledgeFeedback {
  const r = (raw ?? {}) as Record<string, unknown>
  return {
    id: num(r.id),
    askId: num(r.askId),
    helpful: r.helpful === true,
    comment: nullableStr(r.comment),
    givenBy: str(r.givenBy),
    givenAt: str(r.givenAt),
  }
}

export async function submitKnowledgeFeedback(payload: {
  askId: number
  helpful: boolean
  comment?: string | null
}): Promise<KnowledgeFeedback> {
  const { data } = await gapApi.post<unknown>('/v1/knowledge/feedback', {
    askId: payload.askId,
    helpful: payload.helpful,
    comment: payload.comment ?? null,
  })
  return normalizeKnowledgeFeedback(data)
}

export type { PagedModel }
export default gapApi
