import { expect, test } from "@playwright/test"
import { logIn } from "./log-in"

// Logging out ends the session in auth-service, not only in this browser. The
// other tests share the saved session, so this one logs in for a session of its
// own. Not traced, because a trace would record the password.
test.use({ storageState: { cookies: [], origins: [] }, trace: "off" })

test("logging out returns to the landing page and ends the session", async ({
  page,
}) => {
  // Above the timeouts of all the steps together, so a failure names its step.
  test.setTimeout(120_000)
  await logIn(page)
  const loggedInCookies = await page.context().cookies()

  // The account menu. Its label starts with the user's name, which
  // settings.spec.ts changes, so match the plan under it.
  const accountMenu = page
    .getByRole("complementary")
    .getByRole("button", { name: /(Free|Pro) plan/ })
  const logOutItem = page.getByRole("menuitem", { name: "Log out" })
  // The login ends on a page that is still loading, and a click before React
  // has attached to it does nothing. Click until the menu opens, but never while
  // it is open: that would close it.
  await expect(async () => {
    if (!(await logOutItem.isVisible())) await accountMenu.click({ timeout: 2_000 })
    await expect(logOutItem).toBeVisible({ timeout: 1_000 })
  }).toPass({ timeout: 20_000 })
  await logOutItem.click()

  await expect(page).toHaveURL("/")
  await expect(
    page.getByRole("link", { name: "Log in", exact: true }),
  ).toBeVisible()
  await page.goto("/dashboard")
  await expect(page).toHaveURL("/")

  // A copy of the session cookie must be useless too. Without the access token,
  // which stays valid for up to 15 minutes, the app has to ask auth-service.
  const sessionCookie = loggedInCookies.filter(({ name }) => name === "sm_session")
  expect(sessionCookie).toHaveLength(1)
  await page.context().addCookies(sessionCookie)
  const response = await page.request.get("/api/watchlists")
  expect(response.status()).toBe(401)
})
