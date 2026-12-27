import { expect, test } from "@playwright/test"

// Start without the setup project's saved session.
test.use({ storageState: { cookies: [], origins: [] } })

test("landing page offers log in and sign up to a logged-out visitor", async ({
  page,
}) => {
  await page.goto("/")

  await expect(
    page.getByRole("heading", { level: 1, name: "StockMind AI" }),
  ).toBeVisible()
  await expect(
    page.getByRole("link", { name: "Log in", exact: true }),
  ).toHaveAttribute("href", "/login")
  await expect(
    page.getByRole("link", { name: "Sign up", exact: true }),
  ).toHaveAttribute("href", "/signup")
})

test("a wrong password shows an error and stays on the login page", async ({
  page,
}) => {
  await page.goto("/login")
  // An address with no account. The answer is the same as for a wrong password,
  // and it doesn't use up the test user's allowance of failed logins.
  await page.getByLabel("Email", { exact: true }).fill("nobody@example.com")
  await page.getByLabel("Password", { exact: true }).fill("not-the-password")
  await page.getByRole("button", { name: "Log in", exact: true }).click()

  // The timeout covers a slow first database connection in auth-service.
  await expect(page.getByText("Wrong email or password")).toBeVisible({
    timeout: 20_000,
  })
  await expect(page).toHaveURL("/login")
})

test("a logged-out visit to a protected page redirects to the landing page", async ({
  page,
}) => {
  await page.goto("/dashboard")

  await expect(page).toHaveURL("/")
})

test("a logged-out API call gets a 401 problem+json", async ({ page }) => {
  const response = await page.request.get("/api/watchlists")

  expect(response.status()).toBe(401)
  expect(response.headers()["content-type"]).toMatch(
    /^application\/problem\+json/,
  )
  expect(await response.json()).toMatchObject({
    status: 401,
    code: "unauthenticated",
  })
})
