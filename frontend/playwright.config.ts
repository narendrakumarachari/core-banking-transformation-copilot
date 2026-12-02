import { defineConfig, devices } from '@playwright/test'

/**
 * End-to-end tests of the flagship flow against the RUNNING platform
 * (start it first with start-icbtc.ps1 -NoLlm, so no LLM tokens are used).
 * Videos and screenshots double as the recorded demo fallback:
 * `npm run e2e:record` runs the same tests in presentation mode (slowed actions, pauses on every
 * screen, step captions and a click marker; see e2e/demo.ts) and writes the videos to
 * ../docs/walkthroughs/recordings. E2E_PACE scales every pause (default 1; 1.5 = 50% slower).
 */
const RECORD = !!process.env.E2E_RECORD
const VIEWPORT = { width: 1440, height: 900 }

export default defineConfig({
  testDir: './e2e',
  timeout: RECORD ? 600_000 : 120_000,
  retries: 0,
  workers: RECORD ? 1 : undefined,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173',
    viewport: VIEWPORT,
    // Record at full size: Playwright's default scales the video down to 800x450, which blurs the text.
    video: RECORD ? { mode: 'on', size: VIEWPORT } : 'retain-on-failure',
    launchOptions: { slowMo: RECORD ? 150 : 0 },
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  outputDir: './test-results',
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: VIEWPORT } }],
})
