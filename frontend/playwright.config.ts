import fs from "node:fs"
import path from "node:path"
import { defineConfig, devices } from "@playwright/test"
import { AUTH_SERVICE_HEALTH_URL, createAuthEnv } from "./e2e/auth-service"
import { AUTH_FILE } from "./e2e/auth-state"

// Playwright doesn't read .env files, so load .env.local when it exists. A
// variable already set in the shell wins over the file. CI has no .env.local:
// its variables come from the job's environment.
const envFile = path.join(__dirname, ".env.local")
if (fs.existsSync(envFile)) process.loadEnvFile(envFile)

// The test server must never touch production: it runs against the "e2e"
// Neon branch. Compare endpoints rather than whole strings, so a pooled and a
// direct URL for the same branch still count as the same database.
const e2eDatabaseUrl = process.env.E2E_DATABASE_URL
if (!e2eDatabaseUrl) {
  throw new Error(
    "E2E_DATABASE_URL is not set. Add the e2e Neon branch's pooled connection string to .env.local, or to the environment in CI.",
  )
}
// new URL() puts the whole string, password included, on the error it throws
// for a malformed one, so throw one that only names the variable.
const parseDbUrl = (name: string, url: string) => {
  try {
    return new URL(url)
  } catch {
    throw new Error(`${name} is not a valid connection string.`)
  }
}
// A branch copies production's roles with their passwords, so any role but
// the branch-only e2e_runner also logs in to production. This check works
// without DATABASE_URL, which CI doesn't set.
if (parseDbUrl("E2E_DATABASE_URL", e2eDatabaseUrl).username !== "e2e_runner") {
  throw new Error(
    "E2E_DATABASE_URL must log in as e2e_runner, the e2e branch's own role. See README → Testing → One-time setup.",
  )
}
const endpointOf = (name: string, url: string) =>
  parseDbUrl(name, url).hostname.split(".")[0].replace(/-pooler$/, "")
if (
  process.env.DATABASE_URL &&
  endpointOf("E2E_DATABASE_URL", e2eDatabaseUrl) ===
    endpointOf("DATABASE_URL", process.env.DATABASE_URL)
) {
  throw new Error(
    "E2E_DATABASE_URL points at the same Neon endpoint as DATABASE_URL. Tests must run against the e2e branch, not production.",
  )
}

// auth-service connects to the same e2e branch, as its own limited role.
const authDbPassword = process.env.E2E_AUTH_DB_PASSWORD
if (!authDbPassword) {
  throw new Error(
    "E2E_AUTH_DB_PASSWORD is not set. Add the password of the e2e branch's auth_service role to .env.local, or to the environment in CI.",
  )
}
const authEnv = createAuthEnv(e2eDatabaseUrl, authDbPassword)

const baseURL = "http://localhost:3000"

export default defineConfig({
  testDir: "./e2e",
  // A test.only left in a commit would otherwise turn CI green after running
  // one test.
  forbidOnly: !!process.env.CI,
  reporter: [["list"], ["html", { open: "never" }]],
  // `next dev` compiles a route on its first visit, and the data-changing
  // specs reach several of theirs by client-side navigation, which page.goto
  // doesn't wait for. The default 5s can run out mid-compile.
  expect: { timeout: 10_000 },
  use: {
    baseURL,
    trace: "retain-on-failure",
  },
  projects: [
    // Logs in once per run and saves the session for every test after it.
    // Never traced: a trace records what was typed. (log-in.ts keeps the
    // password out of the HTML report.) A screenshot is safe and shows where a
    // failed login got stuck.
    {
      name: "setup",
      testMatch: /auth\.setup\.ts/,
      use: {
        ...devices["Desktop Chrome"],
        trace: "off",
        screenshot: "only-on-failure",
      },
    },
    {
      name: "chromium",
      use: { ...devices["Desktop Chrome"], storageState: AUTH_FILE },
      dependencies: ["setup"],
    },
  ],
  // Never reuse a running server of either kind: it talks to another database.
  // If one is up on :3000 or :8081, Playwright stops with "is already used"
  // instead. A variable set on the process beats .env.local, so these two
  // servers, and only these, talk to the e2e branch.
  webServer: [
    {
      name: "auth-service",
      command: "./mvnw -q spring-boot:run",
      cwd: path.join(__dirname, "../auth-service"),
      url: AUTH_SERVICE_HEALTH_URL,
      reuseExistingServer: false,
      // The first run in CI downloads the service's dependencies.
      timeout: 180_000,
      // Spring reports a failed start on stdout, which Playwright hides by default.
      stdout: "pipe",
      env: authEnv.authService,
    },
    {
      name: "app",
      // Start without the build cache of an earlier run, as CI does. With a
      // reused one, /login has reloaded itself endlessly. Only generated files:
      // the next `npm run dev` rebuilds them.
      command: "rm -rf .next/dev && npm run dev",
      url: `${baseURL}/api/health`,
      reuseExistingServer: false,
      env: { DATABASE_URL: e2eDatabaseUrl, ...authEnv.app },
    },
  ],
})
