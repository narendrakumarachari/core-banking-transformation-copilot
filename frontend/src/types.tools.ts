/**
 * Types for the migration tools: schema compare, code templates,
 * validations and document upload. The contract tests in
 * src/services/api.tools.test.ts pin these shapes.
 */

/** One field of a parsed schema table. */
export interface SchemaField {
  name: string
  type: string
  nullable: boolean
}

/** One table of a parsed schema. */
export interface SchemaTable {
  name: string
  fields: SchemaField[]
}

/** POST /api/v1/schemas/parse response. */
export interface ParsedSchema {
  name: string
  tables: SchemaTable[]
}

export type SchemaMatchType =
  | 'EXACT'
  | 'TYPE_MISMATCH'
  | 'RENAMED'
  | 'MISSING_IN_MODERN'
  | 'MISSING_IN_LEGACY'

/** One row of a schema comparison. */
export interface SchemaFieldComparison {
  legacyField: string | null
  modernField: string | null
  legacyType: string | null
  modernType: string | null
  matchType: SchemaMatchType
  note: string
}

/** One field whose legacy and modern types are incompatible. */
export interface IncompatibleType {
  field: string
  legacyType: string
  modernType: string
}

/** POST /api/v1/schemas/compare response; also the list/detail shape. */
export interface SchemaComparison {
  id: number
  legacyName: string
  modernName: string
  comparedAt: string
  fieldComparisons: SchemaFieldComparison[]
  missingFields: string[]
  incompatibleTypes: IncompatibleType[]
  mandatoryFieldsMissing: string[]
  duplicateCandidates: string[]
  dataQualityIssues: string[]
  summary: string
}

/** POST /api/v1/migration/code-templates response. */
export interface CodeTemplate {
  applicationName: string
  mappingCount: number
  usedApprovedOnly: boolean
  sqlTemplate: string
  javaMappingClass: string
  validationRules: string[]
  reconciliationReport: string
  generatedAt: string
}

/** One executed validation case inside a validation run. */
export interface ValidationCaseResult {
  testCaseId: number
  name: string
  category: string
  passed: boolean
  expectedResult: string
  actualResult: string
  detail: string
}

/** POST /api/v1/validations/run response; also the list/detail shape. */
export interface ValidationRun {
  id: number
  applicationName: string
  runAt: string
  results: ValidationCaseResult[]
  passedCount: number
  failedCount: number
  totalCount: number
}

/** POST /api/v1/knowledge/feedback response. */
export interface KnowledgeFeedback {
  id: number
  askId: number
  helpful: boolean
  comment: string | null
  givenBy: string
  givenAt: string
}

/** Spring PagedModel page block (only the fields the UI reads). */
export interface PagedModelPage {
  size: number
  number: number
  totalElements: number
  totalPages: number
}

/** Spring PagedModel {content, page} wrapper, as every list endpoint returns. */
export interface PagedModel<T> {
  content: T[]
  page: PagedModelPage
}
