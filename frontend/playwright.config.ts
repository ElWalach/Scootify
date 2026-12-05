import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { defineConfig, devices } from '@playwright/test'

/**
 * End-to-end smoke tests (issue #50): the real SPA (Vite dev server, `/api` proxied) against the real backend
 * (`DevServer` on a temp SQLite file, seeded with the dev data, simulation off so the data stays deterministic).
 *
 * Local run: `npm run e2e` from `frontend/`. Port 8080 must be free (or set `BACKEND_PORT=8081`).
 */
const CI = !!process.env.CI
const BACKEND_PORT = Number(process.env.BACKEND_PORT ?? 8080)
const FRONTEND_PORT = 5173
const REPO_ROOT = resolve(import.meta.dirname, '..')

// One fresh database per run. Workers inherit the variable, so they never create a second directory.
process.env.E2E_DB_PATH ??= join(mkdtempSync(join(tmpdir(), 'scootify-e2e-')), 'e2e.db')

export default defineConfig({
  testDir: 'e2e',
  // Scenarios share one backend. Each test creates its own accounts and data, so order does not matter.
  fullyParallel: false,
  forbidOnly: CI,
  retries: CI ? 1 : 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  expect: { timeout: 10_000 },
  use: {
    baseURL: `http://localhost:${FRONTEND_PORT}`,
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
    {
      // Client area on a phone (bottom tabs, bottom sheets); the `chromium` project covers the desktop layout (#123).
      name: 'client-phone',
      testMatch: /client\.spec\.ts$/,
      use: { ...devices['Pixel 7'] },
    },
    {
      // Field-operator area at phone width: `chromium` (Desktop Chrome) runs the desktop sidebar layout, so this
      // project keeps the phone path of service.spec.ts under test (issue #124).
      name: 'service-phone',
      testMatch: /service\.spec\.ts/,
      use: { ...devices['Pixel 7'] },
    },
  ],
  webServer: [
    {
      // Compiles the test classes (DevServer lives there), then starts Tomcat with the seeded temp database.
      command: [
        './mvnw -q -Pskip-frontend test-compile exec:java',
        '-Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test',
        `-Dexec.args=${BACKEND_PORT}`,
        `-Dscootify.db.path=${process.env.E2E_DB_PATH}`,
        '-Dscootify.simulation=false',
      ].join(' '),
      cwd: REPO_ROOT,
      url: `http://localhost:${BACKEND_PORT}/scootify/api/health`,
      timeout: 180_000,
      // A leftover backend on the port would answer with an unknown database: fail loudly instead.
      reuseExistingServer: false,
    },
    {
      command: `npm run dev -- --port ${FRONTEND_PORT} --strictPort`,
      url: `http://localhost:${FRONTEND_PORT}`,
      timeout: 120_000,
      reuseExistingServer: !CI,
      env: { VITE_BACKEND_URL: `http://localhost:${BACKEND_PORT}/scootify` },
    },
  ],
})
