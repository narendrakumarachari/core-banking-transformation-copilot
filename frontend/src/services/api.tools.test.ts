import { describe, expect, it } from 'vitest'
import {
  normalizeCodeTemplate,
  normalizeKnowledgeFeedback,
  normalizeParsedSchema,
  normalizeSchemaComparison,
  normalizeValidationRun,
} from './api.tools'

/**
 * Contract tests: pin the new endpoint shapes from
 * contracts.
 *
 * CONTRACT FIXTURES — the code-template payload below was pinned
 * to a payload captured from a real jar run (live
 * call on :8080: POST /api/v1/migration/code-templates for Savings
 * Account, after the data-migration agent created 6 mappings). The
 * schema-compare, validation, feedback and document fixtures are still
 * written from the agreed contracts, but their shapes were verified
 * key-by-key against live responses from the same run; only their
 * values are illustrative.
 */
describe('schema compare contract', () => {
  // CONTRACT FIXTURE (see header): POST /api/v1/schemas/parse response.
  const parsedLegacy = {
    name: 'legacy-cust-acct',
    tables: [
      {
        name: 'CUST_ACCT',
        fields: [
          { name: 'CUST_ID', type: 'CHAR(10)', nullable: false },
          { name: 'ACCT_BAL', type: 'DECIMAL(15,2)', nullable: false },
          { name: 'OPEN_DT', type: 'DATE', nullable: true },
        ],
      },
    ],
  }

  // CONTRACT FIXTURE (see header): POST /api/v1/schemas/compare response.
  const comparison = {
    id: 1,
    legacyName: 'legacy-cust-acct',
    modernName: 'modern-accounts',
    comparedAt: '2026-11-21T20:30:00.000Z',
    fieldComparisons: [
      {
        legacyField: 'CUST_ID',
        modernField: 'customerId',
        legacyType: 'CHAR(10)',
        modernType: 'BIGINT',
        matchType: 'RENAMED',
        note: 'Field renamed; type widened from CHAR(10) to BIGINT.',
      },
      {
        legacyField: 'ACCT_BAL',
        modernField: 'balance',
        legacyType: 'DECIMAL(15,2)',
        modernType: 'DECIMAL(19,2)',
        matchType: 'EXACT',
        note: '',
      },
      {
        legacyField: 'OPEN_DT',
        modernField: null,
        legacyType: 'DATE',
        modernType: null,
        matchType: 'MISSING_IN_MODERN',
        note: 'No modern field carries the account opening date.',
      },
      {
        legacyField: null,
        modernField: 'currency',
        legacyType: null,
        modernType: 'VARCHAR(3)',
        matchType: 'MISSING_IN_LEGACY',
        note: 'Modern field has no legacy source.',
      },
      {
        legacyField: 'STATUS_CD',
        modernField: 'status',
        legacyType: 'CHAR(1)',
        modernType: 'VARCHAR(20)',
        matchType: 'TYPE_MISMATCH',
        note: 'CHAR(1) code values do not map cleanly to VARCHAR(20).',
      },
    ],
    missingFields: ['OPEN_DT'],
    incompatibleTypes: [{ field: 'STATUS_CD', legacyType: 'CHAR(1)', modernType: 'VARCHAR(20)' }],
    mandatoryFieldsMissing: ['OPEN_DT'],
    duplicateCandidates: ['CUST_ID'],
    dataQualityIssues: ['ACCT_BAL contains 3 rows with negative balances.'],
    summary: '5 fields compared: 1 exact, 1 renamed, 1 missing in modern, 1 missing in legacy, 1 type mismatch.',
  }

  it('maps a parsed schema to the UI model', () => {
    const result = normalizeParsedSchema(parsedLegacy)
    expect(result.name).toBe('legacy-cust-acct')
    expect(result.tables).toHaveLength(1)
    expect(result.tables[0].name).toBe('CUST_ACCT')
    expect(result.tables[0].fields).toHaveLength(3)
    expect(result.tables[0].fields[0]).toEqual({ name: 'CUST_ID', type: 'CHAR(10)', nullable: false })
    expect(result.tables[0].fields[2].nullable).toBe(true)
  })

  it('maps a comparison with every match type to the UI model', () => {
    const result = normalizeSchemaComparison(comparison)
    expect(result.id).toBe(1)
    expect(result.legacyName).toBe('legacy-cust-acct')
    expect(result.modernName).toBe('modern-accounts')
    expect(result.fieldComparisons).toHaveLength(5)
    expect(result.fieldComparisons.map((c) => c.matchType)).toEqual([
      'RENAMED',
      'EXACT',
      'MISSING_IN_MODERN',
      'MISSING_IN_LEGACY',
      'TYPE_MISMATCH',
    ])
    expect(result.fieldComparisons[2].modernField).toBeNull()
    expect(result.fieldComparisons[3].legacyField).toBeNull()
    expect(result.missingFields).toEqual(['OPEN_DT'])
    expect(result.incompatibleTypes).toEqual([
      { field: 'STATUS_CD', legacyType: 'CHAR(1)', modernType: 'VARCHAR(20)' },
    ])
    expect(result.mandatoryFieldsMissing).toEqual(['OPEN_DT'])
    expect(result.duplicateCandidates).toEqual(['CUST_ID'])
    expect(result.dataQualityIssues).toHaveLength(1)
    expect(result.summary).toContain('5 fields compared')
  })

  it('tolerates a missing/partial comparison without crashing', () => {
    const result = normalizeSchemaComparison({})
    expect(result.id).toBe(0)
    expect(result.fieldComparisons).toEqual([])
    expect(result.missingFields).toEqual([])
    expect(result.incompatibleTypes).toEqual([])
    expect(result.summary).toBe('')
  })
})

describe('migration code templates contract', () => {
  // CONTRACT FIXTURE — pinned to a payload captured from a
  // real jar run (live call, POST /api/v1/migration/code-templates
  // for Savings Account after the data-migration agent created 6 mappings).
  const template = {
    id: 1,
    applicationName: 'Savings Account',
    mappingCount: 6,
    usedApprovedOnly: false,
    sqlTemplate: "-- Generated template — review before use; not a validated migration.\n-- Migration template for Savings Account (6 mappings).\n-- DO NOT run against production data without human review.\n\nINSERT INTO customers (id, fullName)\nSELECT\n    /* LOOKUP: resolve the customer by legacy id before linking the account */ CUST_ID AS id,\n    CUST_NAME AS fullName\nFROM legacy_savings_account;\n\nINSERT INTO accounts (accountNumber, balance, currency, status)\nSELECT\n    CUST_ACCT AS accountNumber,\n    /* legacy amount is integer cents */ ACCT_BAL / 100 AS balance,\n    ACCT_CURR AS currency,\n    /* LOOKUP: status codes A=ACTIVE, D=DORMANT, C=CLOSED; unknown codes quarantined */ ACCT_STATUS AS status\nFROM legacy_savings_account;\n",
    javaMappingClass: "// Generated template — review before use; not a validated migration.\n// Migration mapping class for Savings Account — generated from 6 migration mappings. Review before use.\n\nimport java.math.BigDecimal;\nimport java.util.HashMap;\nimport java.util.Map;\n\npublic class SavingsAccountFieldMapper {\n\n    /** Maps one legacy row to target fields. */\n    public Map<String, Object> map(Map<String, Object> legacyRow) {\n        Map<String, Object> target = new HashMap<>();\n        // CUST_ID -> Customer.id (LOOKUP: resolve the customer by legacy id before linking the account)\n        target.put(\"id\", legacyRow.get(\"CUST_ID\"));\n        // CUST_ACCT -> Account.accountNumber (DIRECT_COPY: legacy customer account number is the new account number)\n        target.put(\"accountNumber\", legacyRow.get(\"CUST_ACCT\"));\n        // ACCT_BAL -> Account.balance (TYPE_CONVERSION: legacy amount is integer cents, divide by 100)\n        target.put(\"balance\", new BigDecimal(String.valueOf(legacyRow.get(\"ACCT_BAL\"))).divide(new BigDecimal(\"100\")));\n        // ACCT_CURR -> Account.currency (DIRECT_COPY: ISO currency code is kept as-is)\n        target.put(\"currency\", legacyRow.get(\"ACCT_CURR\"));\n        // CUST_NAME -> Customer.fullName (DIRECT_COPY: legacy customer name)\n        target.put(\"fullName\", legacyRow.get(\"CUST_NAME\"));\n        // ACCT_STATUS -> Account.status (LOOKUP: status codes A=ACTIVE, D=DORMANT, C=CLOSED; unknown codes quarantined)\n        target.put(\"status\", legacyRow.get(\"ACCT_STATUS\"));\n        return target;\n    }\n}\n",
    validationRules: [
      "Generated template — review before use; not a validated migration.",
      "id must not be null (mapped from CUST_ID)",
      "id: values not found in the lookup table must be quarantined for manual review",
      "accountNumber must not be null (mapped from CUST_ACCT)",
      "balance must not be null (mapped from ACCT_BAL)",
      "balance must be >= 0",
      "currency must not be null (mapped from ACCT_CURR)",
      "fullName must not be null (mapped from CUST_NAME)",
      "status must not be null (mapped from ACCT_STATUS)",
      "status: values not found in the lookup table must be quarantined for manual review",
    ],
    reconciliationReport: "Generated template — review before use; not a validated migration.\nReconciliation report for Savings Account\nMappings applied: 6 (all mappings — none approved)\nTarget entities: Customer, Account\nChecks to run after applying the template:\n- Source rows in the legacy extract vs mapped rows in each target table (counts must match; every unmapped row is listed as an exception).\n- Null checks: no target row may have a null value for a mapped mandatory field.\n- Balance checks: the sum of mapped balances must equal the legacy control total.\n- Lookup checks: every LOOKUP value must resolve; unresolved values are quarantined.\nSource row counts are not recorded by this generator — count the legacy extract before applying the template and record the totals here.\n",
    generatedAt: '2026-11-22T03:04:11.921575862Z',
  }

  it('maps a generated template to the UI model', () => {
    const result = normalizeCodeTemplate(template)
    expect(result.applicationName).toBe('Savings Account')
    expect(result.mappingCount).toBe(6)
    expect(result.usedApprovedOnly).toBe(false)
    expect(result.sqlTemplate).toContain('INSERT INTO customers')
    expect(result.javaMappingClass).toContain('SavingsAccountFieldMapper')
    expect(result.validationRules).toHaveLength(10)
    expect(result.validationRules[1]).toContain('CUST_ID')
    expect(result.reconciliationReport).toContain('Mappings applied: 6')
  })

  it('tolerates a missing/partial template without crashing', () => {
    const result = normalizeCodeTemplate({})
    expect(result.applicationName).toBe('')
    expect(result.mappingCount).toBe(0)
    expect(result.usedApprovedOnly).toBe(false)
    expect(result.validationRules).toEqual([])
  })
})

describe('demo validations contract', () => {
  // CONTRACT FIXTURE (see header): POST /api/v1/validations/run response.
  const run = {
    id: 1,
    applicationName: 'Savings Account',
    runAt: '2026-11-21T20:32:00.000Z',
    results: [
      {
        testCaseId: 1,
        name: 'Deposit increases the account balance',
        category: 'UNIT',
        passed: true,
        expectedResult: '201 with a COMPLETED transaction; balance up by exactly 100.',
        actualResult: '201 with a COMPLETED transaction; balance up by exactly 100.',
        detail: 'Ran against synthetic account 1.',
      },
      {
        testCaseId: 3,
        name: 'Overdraft withdrawal is rejected and the balance is unchanged',
        category: 'BOUNDARY',
        passed: false,
        expectedResult: '400 with an insufficient-funds error; balance unchanged.',
        actualResult: '400 returned, but the balance moved by 1.',
        detail: 'Balance before 1000.00, after 999.00.',
      },
    ],
    passedCount: 1,
    failedCount: 1,
    totalCount: 2,
  }

  it('maps a validation run with a pass and a fail to the UI model', () => {
    const result = normalizeValidationRun(run)
    expect(result.id).toBe(1)
    expect(result.applicationName).toBe('Savings Account')
    expect(result.passedCount).toBe(1)
    expect(result.failedCount).toBe(1)
    expect(result.totalCount).toBe(2)
    expect(result.results).toHaveLength(2)
    expect(result.results[0].passed).toBe(true)
    expect(result.results[1].passed).toBe(false)
    expect(result.results[1].actualResult).toContain('balance moved by 1')
    expect(result.results[1].detail).toContain('999.00')
  })

  it('derives counts from the results when the backend omits them', () => {
    const { passedCount, failedCount, totalCount, ...rest } = run
    void passedCount
    void failedCount
    void totalCount
    const result = normalizeValidationRun(rest)
    expect(result.passedCount).toBe(1)
    expect(result.failedCount).toBe(1)
    expect(result.totalCount).toBe(2)
  })

  it('tolerates a missing/partial run without crashing', () => {
    const result = normalizeValidationRun({})
    expect(result.results).toEqual([])
    expect(result.passedCount).toBe(0)
    expect(result.failedCount).toBe(0)
    expect(result.totalCount).toBe(0)
  })
})

describe('knowledge feedback contract', () => {
  // CONTRACT FIXTURE (see header): POST /api/v1/knowledge/feedback response.
  const feedback = {
    id: 7,
    askId: 42,
    helpful: true,
    comment: 'The cited rate matched the product guide.',
    givenBy: 'admin@abcbank.demo',
    givenAt: '2026-11-21T20:33:00.000Z',
  }

  it('maps a feedback record to the UI model', () => {
    const result = normalizeKnowledgeFeedback(feedback)
    expect(result.id).toBe(7)
    expect(result.askId).toBe(42)
    expect(result.helpful).toBe(true)
    expect(result.comment).toContain('cited rate')
    expect(result.givenBy).toBe('admin@abcbank.demo')
  })

  it('tolerates a null comment', () => {
    const result = normalizeKnowledgeFeedback({ ...feedback, comment: null })
    expect(result.comment).toBeNull()
    expect(result.helpful).toBe(true)
  })
})
