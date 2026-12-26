import type { NextResponse } from "next/server"
import type { AccessToken, SessionTokens } from "@/lib/auth/auth-service"

const isProduction = process.env.NODE_ENV === "production"

// The __Host- prefix makes the browser refuse the cookie unless it is Secure and
// was set by this exact host. Development goes without both, because Safari
// rejects Secure cookies on http://localhost.
const prefix = isProduction ? "__Host-" : ""

/** Long-lived token that only auth-service can check. Exchanged for access tokens. */
export const SESSION_COOKIE = `${prefix}sm_session`
/** Short-lived JWT that says who the user is. */
export const ACCESS_COOKIE = `${prefix}sm_access`

// The longest a session can last. auth-service enforces the real limits, which
// include ending a session after 7 days without use.
const SESSION_MAX_AGE_SECONDS = 60 * 60 * 24 * 30

const options = {
  httpOnly: true,
  secure: isProduction,
  sameSite: "lax",
  path: "/",
} as const

export function setAccessCookie(response: NextResponse, access: AccessToken): void {
  response.cookies.set(ACCESS_COOKIE, access.accessToken, {
    ...options,
    expires: new Date(access.accessExpiresAt),
  })
}

export function setSessionCookies(response: NextResponse, tokens: SessionTokens): void {
  setAccessCookie(response, tokens)
  response.cookies.set(SESSION_COOKIE, tokens.sessionToken, {
    ...options,
    maxAge: SESSION_MAX_AGE_SECONDS,
  })
}

export function clearSessionCookies(response: NextResponse): void {
  // Not cookies.delete(): it leaves out Secure, and browsers ignore a __Host-
  // cookie without it, so the user would stay logged in.
  for (const name of [ACCESS_COOKIE, SESSION_COOKIE]) {
    response.cookies.set(name, "", { ...options, maxAge: 0 })
  }
}
