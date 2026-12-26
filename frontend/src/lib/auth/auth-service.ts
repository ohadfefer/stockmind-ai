/**
 * Server-to-server client for auth-service (the Spring app in /auth-service),
 * which owns passwords and sessions. Never import this from a client component:
 * it sends the shared service key.
 */

export interface AccessToken {
  accessToken: string
  /** ISO 8601. */
  accessExpiresAt: string
}

export interface SessionTokens extends AccessToken {
  sessionToken: string
}

/**
 * Longer than the 5 s auth-service may wait for a database connection. A refresh
 * that times out sends a user with a valid session to the landing page.
 */
const TIMEOUT_MS = 10_000

/** Logout works without an answer: the cookies are cleared either way. */
const LOGOUT_TIMEOUT_MS = 5000

/**
 * Login and signup get longer: giving up on a signup that then succeeds shows an
 * error for an account that exists. The first database connection is slow,
 * above all from a laptop far from the database.
 */
const CREDENTIALS_TIMEOUT_MS = 15_000

/** An error answer from auth-service. A network failure or timeout throws fetch's own error. */
export class AuthServiceError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly detail: string | undefined,
    readonly retryAfter: string | null,
  ) {
    super(`auth-service answered ${status} ${code}`)
    this.name = "AuthServiceError"
  }
}

function getConfig(): { url: string; key: string } {
  const url = process.env.AUTH_SERVICE_URL
  const key = process.env.AUTH_SERVICE_KEY
  if (!url || !key) {
    throw new Error("AUTH_SERVICE_URL and AUTH_SERVICE_KEY must be set in environment")
  }
  // Passwords and the service key travel over this connection.
  const { protocol, hostname } = new URL(url)
  if (protocol !== "https:" && hostname !== "localhost") {
    throw new Error("AUTH_SERVICE_URL must use https, except on localhost")
  }
  return { url, key }
}

async function request(
  method: "POST" | "DELETE",
  path: string,
  { headers, body, timeoutMs = TIMEOUT_MS }: {
    headers?: Record<string, string>
    body?: unknown
    timeoutMs?: number
  },
): Promise<Response> {
  const { url, key } = getConfig()
  const res = await fetch(new URL(path, url), {
    method,
    headers: {
      "X-Service-Key": key,
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      ...headers,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    cache: "no-store",
    signal: AbortSignal.timeout(timeoutMs),
  })
  if (res.ok) return res

  const problem = await res.json().catch(() => null)
  throw new AuthServiceError(
    res.status,
    typeof problem?.code === "string" ? problem.code : "unknown_error",
    typeof problem?.detail === "string" ? problem.detail : undefined,
    res.headers.get("retry-after"),
  )
}

export interface Credentials {
  email: string
  password: string
}

/** Creates the account and logs it in. */
export async function signUp(
  credentials: Credentials,
  clientIp: string,
): Promise<SessionTokens> {
  const res = await request("POST", "/v1/users", {
    headers: { "X-Client-IP": clientIp },
    body: credentials,
    timeoutMs: CREDENTIALS_TIMEOUT_MS,
  })
  return res.json()
}

export async function logIn(
  credentials: Credentials,
  clientIp: string,
): Promise<SessionTokens> {
  const res = await request("POST", "/v1/sessions", {
    headers: { "X-Client-IP": clientIp },
    body: credentials,
    timeoutMs: CREDENTIALS_TIMEOUT_MS,
  })
  return res.json()
}

export async function refreshAccessToken(
  sessionToken: string,
  timeoutMs?: number,
): Promise<AccessToken> {
  const res = await request("POST", "/v1/sessions/refresh", {
    headers: { Authorization: `Bearer ${sessionToken}` },
    timeoutMs,
  })
  return res.json()
}

export async function logOut(sessionToken: string): Promise<void> {
  await request("DELETE", "/v1/sessions/current", {
    headers: { Authorization: `Bearer ${sessionToken}` },
    timeoutMs: LOGOUT_TIMEOUT_MS,
  })
}
