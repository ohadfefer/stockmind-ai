import { test as setup } from "@playwright/test"
import { AUTH_FILE } from "./auth-state"
import { logIn } from "./log-in"

setup("log in as the e2e test user", async ({ page }) => {
  // Above the login's own timeouts, so a stuck login fails there, with the URL.
  setup.setTimeout(90_000)
  await logIn(page)
  await page.context().storageState({ path: AUTH_FILE })
})
