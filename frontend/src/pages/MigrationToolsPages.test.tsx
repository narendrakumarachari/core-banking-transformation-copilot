import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import SchemaCompare from './SchemaCompare'
import CodeTemplates from './CodeTemplates'
import Validations from './Validations'
import KnowledgeAssistant from './KnowledgeAssistant'

/**
 * Page-render tests: each new page is rendered from
 * the EXACT shapes in contracts, passed through the real
 * normalisers — the same pattern as AgentPages.test.tsx.
 *
 * CONTRACT FIXTURES — the code-template mock below was pinned
 * to a payload captured from a real jar run (live
 * call on :8080: POST /api/v1/migration/code-templates for Savings
 * Account, after the data-migration agent created 6 mappings). The other
 * mocks are still written from the agreed contracts, but their shapes
 * were verified key-by-key against live responses from the same run;
 * only their values are illustrative.
 */
const toolFixtures = vi.hoisted(() => ({
  parsedLegacy: {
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
  },
  parsedModern: {
    name: 'modern-accounts',
    tables: [
      {
        name: 'account',
        fields: [
          { name: 'customerId', type: 'BIGINT', nullable: false },
          { name: 'balance', type: 'DECIMAL(19,2)', nullable: false },
          { name: 'currency', type: 'VARCHAR(3)', nullable: false },
          { name: 'status', type: 'VARCHAR(20)', nullable: false },
        ],
      },
    ],
  },
  comparison: {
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
  },
  template: {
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
  },
  validationRun: {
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
  },
  documents: [
    {
      id: 1,
      title: 'Savings Account Product Guide',
      source: 'docs/savings-account-guide.md',
      content: 'Interest is calculated daily on the closing balance and credited monthly.',
      createdAt: '2026-11-20T10:00:00.000Z',
    },
    {
      id: 2,
      title: 'Core Banking Operations Manual',
      source: 'docs/operations-manual.md',
      content: 'Savings accounts support deposits, withdrawals, and standing instructions.',
      createdAt: '2026-11-20T10:05:00.000Z',
    },
  ],
  applications: [
    { id: 1, name: 'Savings Account', domain: 'Accounts', status: 'ANALYZED', riskLevel: 'MEDIUM', modernizationStrategy: 'REFACTOR' },
    { id: 2, name: 'Payment Engine', domain: 'Payments', status: 'IN_MODERNIZATION', riskLevel: 'HIGH', modernizationStrategy: 'RE_ARCHITECT' },
  ],
}))

vi.mock('../services/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api')>()
  return {
    ...actual,
    getApplications: async () =>
      toolFixtures.applications.map((a, i) => actual.normalizeApplication(a, i)),
    getSystemInfo: async () => ({
      provider: 'mock',
      model: 'icbtc-mock-llm-1',
      version: '0.1.0-SNAPSHOT',
    }),
    getKnowledgeDocuments: async () => toolFixtures.documents,
  }
})

vi.mock('../services/api.tools', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../services/api.tools')>()
  return {
    ...actual,
    parseSchema: async (file: File) =>
      actual.normalizeParsedSchema(
        file.name.includes('modern') ? toolFixtures.parsedModern : toolFixtures.parsedLegacy,
      ),
    compareSchemas: async () =>
      actual.normalizeSchemaComparison(toolFixtures.comparison),
    listSchemaComparisons: async () => [
      actual.normalizeSchemaComparison(toolFixtures.comparison),
    ],
    getSchemaComparison: async () =>
      actual.normalizeSchemaComparison(toolFixtures.comparison),
    generateCodeTemplates: async () =>
      actual.normalizeCodeTemplate(toolFixtures.template),
    getLatestCodeTemplates: async () =>
      actual.normalizeCodeTemplate(toolFixtures.template),
    runValidations: async () =>
      actual.normalizeValidationRun(toolFixtures.validationRun),
    listValidationRuns: async () => [
      actual.normalizeValidationRun(toolFixtures.validationRun),
    ],
    getValidationRun: async () =>
      actual.normalizeValidationRun(toolFixtures.validationRun),
    uploadKnowledgeDocument: async (file: File) => ({
      id: 3,
      title: file.name.replace(/\.[^.]+$/, ''),
      source: file.name,
      content: '',
      createdAt: '2026-11-21T20:33:00.000Z',
    }),
  }
})

describe('Schema Compare page', () => {
  it('parses two uploaded schemas and renders every match type plus the issue sections', async () => {
    const { container } = render(
      <MemoryRouter>
        <SchemaCompare />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Past comparisons', {}, { timeout: 5000 })).toBeInTheDocument()
    const inputs = container.querySelectorAll('input[type="file"]')
    expect(inputs).toHaveLength(2)

    fireEvent.change(inputs[0], {
      target: { files: [new File(['CREATE TABLE CUST_ACCT (CUST_ID CHAR(10));'], 'legacy.sql')] },
    })
    fireEvent.change(inputs[1], {
      target: { files: [new File(['{"name":"modern-accounts"}'], 'modern.json')] },
    })
    expect(await screen.findByText(/legacy-cust-acct — 1 tables, 3 fields/)).toBeInTheDocument()
    expect(screen.getByText(/modern-accounts — 1 tables, 4 fields/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Compare schemas' }))
    expect(await screen.findByText('legacy-cust-acct → modern-accounts', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('5 fields compared: 1 exact, 1 renamed, 1 missing in modern, 1 missing in legacy, 1 type mismatch.')).toBeInTheDocument()
    for (const matchType of ['EXACT', 'TYPE_MISMATCH', 'RENAMED', 'MISSING_IN_MODERN', 'MISSING_IN_LEGACY']) {
      expect(screen.getByText(matchType)).toBeInTheDocument()
    }
    expect(screen.getByText('Missing fields (1)')).toBeInTheDocument()
    expect(screen.getByText('Incompatible types (1)')).toBeInTheDocument()
    expect(screen.getByText('Mandatory fields missing (1)')).toBeInTheDocument()
    expect(screen.getByText('Duplicate candidates (1)')).toBeInTheDocument()
    expect(screen.getByText('Data-quality issues (1)')).toBeInTheDocument()
    expect(screen.getByText('ACCT_BAL contains 3 rows with negative balances.')).toBeInTheDocument()
    expect(screen.getByText('CHAR(1) → VARCHAR(20)')).toBeInTheDocument()
  })

  it('lists past comparisons', async () => {
    render(
      <MemoryRouter>
        <SchemaCompare />
      </MemoryRouter>,
    )
    expect(await screen.findByText('1 comparisons')).toBeInTheDocument()
    expect(screen.getByText('legacy-cust-acct → modern-accounts')).toBeInTheDocument()
  })
})

describe('Code Templates page', () => {
  it('renders the latest template with SQL + Java blocks, rules, reconciliation and the unapproved-mappings chip', async () => {
    render(
      <MemoryRouter>
        <CodeTemplates />
      </MemoryRouter>,
    )

    // The template renders only after TWO sequential async hops
    // (applications, then the latest template for the selected app), so
    // the default 1s findByText budget is too tight when the machine is
    // busy — a slow run showed the page mid-load
    // (selector populated, template skeleton showing) when it gave up.
    expect(await screen.findByText('SQL transformation template', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText(/INSERT INTO customer/)).toBeInTheDocument()
    expect(screen.getByText(/public class SavingsAccountFieldMapper/)).toBeInTheDocument()
    expect(screen.getByText('Includes unapproved mappings')).toBeInTheDocument()
    expect(screen.getByText('6 mappings')).toBeInTheDocument()
    expect(screen.getByText('id must not be null (mapped from CUST_ID)')).toBeInTheDocument()
    expect(screen.getByText('balance must be >= 0')).toBeInTheDocument()
    expect(screen.getByText(/Mappings applied: 6/)).toBeInTheDocument()
    // The disclaimer appears five times with the live fixture: the page's
    // own info alert, the first line of both the SQL and Java blocks (the
    // generator prefixes both with it), validation rule [0], and the first
    // line of the reconciliation report — so getByText would be ambiguous.
    expect(screen.getAllByText(/Generated template — review before use/)).toHaveLength(5)
    expect(screen.getAllByRole('button', { name: 'Download' })).toHaveLength(2)
  })

  it('generating reports the mapping count and the unapproved-mappings source', async () => {
    render(
      <MemoryRouter>
        <CodeTemplates />
      </MemoryRouter>,
    )
    expect(await screen.findByText('SQL transformation template', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Generate' }))
    expect(
      await screen.findByText(/Generated migration templates for Savings Account from 6 mappings — review before use\./),
    ).toBeInTheDocument()
  })
})

describe('Validations page', () => {
  it('runs validations and renders per-case pass/fail with expected vs actual', async () => {
    render(
      <MemoryRouter>
        <Validations />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Past runs', {}, { timeout: 5000 })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Run validations' }))
    expect(await screen.findByText('Deposit increases the account balance')).toBeInTheDocument()
    expect(screen.getByText('Overdraft withdrawal is rejected and the balance is unchanged')).toBeInTheDocument()
    // "Passed"/"Failed" appear both in the results table and in the past-runs list.
    expect(screen.getAllByText('Passed').length).toBeGreaterThanOrEqual(1)
    expect(screen.getAllByText('Failed').length).toBeGreaterThanOrEqual(1)
    expect(screen.getByText('400 with an insufficient-funds error; balance unchanged.')).toBeInTheDocument()
    expect(screen.getByText('400 returned, but the balance moved by 1.')).toBeInTheDocument()
    expect(screen.getByText('Balance before 1000.00, after 999.00.')).toBeInTheDocument()
    expect(screen.getByText('1 passed')).toBeInTheDocument()
    expect(screen.getByText('1 failed')).toBeInTheDocument()
    expect(screen.getByText('2 total')).toBeInTheDocument()
  })

  it('lists past runs', async () => {
    render(
      <MemoryRouter>
        <Validations />
      </MemoryRouter>,
    )
    expect(await screen.findByText('1 runs')).toBeInTheDocument()
    expect(screen.getByText(/1 passed · 1 failed · 2 total/)).toBeInTheDocument()
  })
})

describe('Ask AI page: document upload', () => {
  it('lists indexed documents and uploads a new one into the list', async () => {
    const { container } = render(
      <MemoryRouter>
        <KnowledgeAssistant />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Savings Account Product Guide', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByText('Core Banking Operations Manual')).toBeInTheDocument()
    expect(screen.getByText('2 documents')).toBeInTheDocument()

    const input = container.querySelector('input[type="file"]')
    expect(input).not.toBeNull()
    fireEvent.change(input!, {
      target: { files: [new File(['Interest is 3.25%.'], 'rate-guide.md')] },
    })
    expect(screen.getByText(/rate-guide\.md/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Upload document' }))
    expect(await screen.findByText(/“rate-guide” uploaded and indexed/)).toBeInTheDocument()
    expect(screen.getByText('3 documents')).toBeInTheDocument()
    expect(screen.getByText('rate-guide')).toBeInTheDocument()
  })
})
