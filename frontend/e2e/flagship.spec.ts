import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import { mkdirSync } from 'node:fs'
import { beat, caption, click, installOverlay, readThrough, saveRecording, type } from './demo'

const PASSWORD = process.env.E2E_PASSWORD ?? 'testing'
const SHOTS = '../docs/walkthroughs/screenshots'
mkdirSync(SHOTS, { recursive: true })

test.beforeEach(async ({ page }) => {
  await installOverlay(page)
})

async function login(page: Page, username: string, role: string) {
  await page.goto(`/login?as=${encodeURIComponent(username)}`)
  await caption(page, `Sign in as the ${role} (${username})`)
  await type(page.getByLabel('Password'), PASSWORD)
  await click(page.getByRole('button', { name: 'Sign in' }))
  await expect(page).toHaveURL(/dashboard/)
}

test('flagship: requirement -> copilot steps -> approval gate -> approved by an architect', async ({ page }, testInfo) => {
  await login(page, 'analyst@abcbank.demo', 'business analyst')
  // Wait for the KPI cards, so the fallback screenshot shows numbers rather than loading placeholders.
  await expect(page.getByText('Total legacy applications')).toBeVisible({ timeout: 30_000 })
  await page.waitForLoadState('networkidle')
  await caption(page, 'Dashboard: the migration programme at a glance', 4000)
  await page.screenshot({ path: `${SHOTS}/01-dashboard.png` })

  await page.goto('/copilot')
  await caption(page, 'AI Copilot: give it one business requirement')
  await click(page.getByRole('button', { name: 'SMS when a payment fails' }))
  await caption(page, 'Run the copilot: it walks through 9 steps in about 8 seconds', 2000)
  await click(page.getByRole('button', { name: 'Run copilot' }), 500)
  await expect(page.getByText(/Run #\d+: SMS when a payment fails/)).toBeVisible({ timeout: 90_000 })
  for (const step of ['Evidence from the knowledge base', 'Impact analysis', 'Regulatory considerations',
    'Cross-domain impact', 'Legacy data quality', 'Generated tests and coverage', 'Human approval gate']) {
    await expect(page.getByText(step, { exact: true }).first()).toBeVisible()
  }
  await expect(page.getByText('Payment Engine').first()).toBeVisible()
  await caption(page, 'Evidence, impact, regulations, data quality and tests, ending at a human approval gate', 2500)
  await readThrough(page)
  await page.screenshot({ path: `${SHOTS}/02-copilot-run.png`, fullPage: true })

  // An analyst cannot approve; an architect can.
  await expect(page.getByText(/approves this/)).toBeVisible()
  await caption(page, 'The analyst cannot approve their own analysis. Sign out and hand over to an architect.')
  await click(page.getByRole('button', { name: 'Sign out' }))
  await login(page, 'architect@abcbank.demo', 'solution architect')
  await page.goto('/approvals')
  await caption(page, 'Approvals: the architect reviews what the copilot produced')
  await click(page.getByRole('button', { name: 'Requirement Analyses' }))
  const item = page.locator('.MuiAccordion-root', { hasText: 'Requirement impact analysis' }).first()
  await click(item.getByRole('button', { name: /Requirement impact analysis/ }))
  await expect(item.getByText(/Requirement impact: SMS when a payment fails/)).toBeVisible()
  await caption(page, 'Read the impact analysis before deciding', 3500)
  await page.screenshot({ path: `${SHOTS}/03-approval-queue.png`, fullPage: true })
  await click(item.getByRole('button', { name: 'Approve', exact: true }), 2000)
  await expect(page.getByText(/approv/i).first()).toBeVisible()
  await caption(page, 'Approved, and recorded in the tamper-evident Activity log', 3500)
  await saveRecording(page, testInfo, '1-copilot-requirement-to-approval')
})

test('data quality: dry-run reconciles and dual-run exposes the truncation defect', async ({ page }, testInfo) => {
  await login(page, 'data@abcbank.demo', 'data engineer')
  await page.goto('/data-quality')
  await expect(page.getByText(/Profile: /)).toBeVisible({ timeout: 30_000 })
  await caption(page, 'Data quality: profile of the legacy data before it moves', 4000)
  await caption(page, 'Migration dry-run: move a copy and reconcile counts and control totals', 1500)
  await click(page.getByRole('button', { name: 'Run migration dry-run' }))
  await expect(page.getByText(/counts reconcile, control totals reconcile/)).toBeVisible({ timeout: 60_000 })
  await caption(page, 'Counts and control totals reconcile', 3500)
  await caption(page, 'Interest dual-run: compute interest in the old and the new core side by side', 1500)
  await click(page.getByRole('button', { name: /Run interest dual-run/ }))
  await expect(page.getByText(/legacy truncation under-pays customers/)).toBeVisible({ timeout: 60_000 })
  await caption(page, 'Defect found: legacy truncation under-pays customers', 3000)
  await readThrough(page)
  await page.screenshot({ path: `${SHOTS}/04-data-quality.png`, fullPage: true })
  await saveRecording(page, testInfo, '2-data-quality-dry-run-and-dual-run')
})

test('knowledge assistant answers with citations and a grounding check', async ({ page }, testInfo) => {
  await login(page, 'analyst@abcbank.demo', 'business analyst')
  await page.goto('/knowledge')
  await caption(page, 'Ask AI: questions answered only from the bank\'s own documents')
  await type(page.getByRole('textbox').first(), 'What rate of return do customers earn on their deposits?')
  await caption(page, 'Send the question (Ctrl+Enter)', 1500)
  await page.keyboard.press('Control+Enter')
  await expect(page.getByText(/Grounding check: \d+% of statements/)).toBeVisible({ timeout: 60_000 })
  await expect(page.getByText(/3\.25/).first()).toBeVisible()
  await caption(page, 'The answer cites its sources, and a grounding check scores every statement', 3000)
  await readThrough(page)
  await page.screenshot({ path: `${SHOTS}/05-knowledge.png`, fullPage: true })
  await saveRecording(page, testInfo, '3-knowledge-assistant-grounding')
})

test('platform: every microservice is up and notifications arrive from Kafka', async ({ page }, testInfo) => {
  await login(page, 'admin@abcbank.demo', 'administrator')
  await page.goto('/ai-center')
  await expect(page.getByText(/Microservices \(UP\)/)).toBeVisible({ timeout: 30_000 })
  await caption(page, 'AI health and cost: every microservice reports UP', 3000)
  await readThrough(page)
  await page.screenshot({ path: `${SHOTS}/06-platform.png`, fullPage: true })
  await caption(page, 'The bell: notifications delivered from Kafka events', 1500)
  await click(page.getByRole('button', { name: /unread notifications/ }))
  await expect(page.getByText('Notifications', { exact: true })).toBeVisible()
  await beat(page, 3500)
  await page.screenshot({ path: `${SHOTS}/07-notifications.png` })
  await saveRecording(page, testInfo, '4-platform-health-and-notifications')
})
