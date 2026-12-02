// npm run e2e:record -- runs the e2e tests in presentation mode and writes the walkthrough videos.
import { spawnSync } from 'node:child_process'
const r = spawnSync('npx', ['playwright', 'test', ...process.argv.slice(2)], {
  stdio: 'inherit', shell: true, env: { ...process.env, E2E_RECORD: '1' },
})
process.exit(r.status ?? 1)
