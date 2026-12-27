import { expect, type Page } from "@playwright/test"

/**
 * Logs in through the login page as the e2e test user and waits for the
 * dashboard. Call it only where tracing is off: a trace records the password.
 */
export async function logIn(page: Page): Promise<void> {
  const email = process.env.E2E_EMAIL
  const password = process.env.E2E_PASSWORD
  if (!email || !password) {
    throw new Error(
      "E2E_EMAIL and E2E_PASSWORD must be set, in .env.local or in the environment in CI.",
    )
  }

  // Repeated until the login request goes out: before React has attached to the
  // form, submitting it only reloads the page.
  await expect(async () => {
    await page.goto("/login")
    await page.getByLabel("Email", { exact: true }).fill(email)
    await Promise.all([
      page.waitForRequest("**/api/session", { timeout: 3_000 }),
      // Not fill() and a click. The HTML report titles a fill step
      // Fill "<value>", and a failed test saves the text of every field, so
      // either could write the password into the report. This way the field is
      // empty again before Playwright can look at it. logged-out.spec.ts covers
      // the button.
      page
        .getByLabel("Password", { exact: true })
        .evaluate((input: HTMLInputElement, value) => {
          input.value = value
          input.form?.requestSubmit()
          input.value = ""
        }, password),
    ])
  }).toPass({ timeout: 20_000 })

  // An assertion rather than waitForURL, so a failure prints where the login got
  // stuck: still on /login means auth-service refused it or didn't answer, and
  // /onboarding means the test user's auth_id isn't linked in the e2e branch.
  // The longer timeout covers a slow first database connection and `next dev`
  // compiling /dashboard on its first visit.
  await expect(page).toHaveURL("/dashboard", { timeout: 30_000 })
}
