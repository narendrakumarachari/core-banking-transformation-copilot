import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    // Unit tests only; Playwright end-to-end specs live in e2e/ and run with npm run e2e.
    include: ['src/**/*.test.{ts,tsx}'],
    // 10s, not the 5s default: isolated page-render tests take 3.4–3.8s
    // even with everything mocked (jsdom + MUI), and full-suite runs on
    // this 1.5-CPU VM share the machine with concurrent backend Maven
    // runs — the 5s limit trips on contention, not on hangs (verified:
    // the same tests pass in isolation). This is hardening against that
    // contention, not a mask for a slow test.
    testTimeout: 10000,
  },
})
