import { cache } from "react"
import { cookies } from "next/headers"
import { verifyAccessToken, type SessionUser } from "@/lib/auth/access-token"
import { ACCESS_COOKIE, SESSION_COOKIE } from "@/lib/auth/cookies"

export interface Session {
  user: SessionUser
}

/**
 * The logged-in user, or null. Reads only the cookies: proxy.ts has already
 * refreshed the access token by the time a page or route handler runs.
 *
 * Both cookies are required. A refresh that finishes just after a logout can put
 * the access cookie back, and without the session cookie it must not count.
 */
export const getSession = cache(async (): Promise<Session | null> => {
  const store = await cookies()
  if (!store.has(SESSION_COOKIE)) return null
  const verified = await verifyAccessToken(store.get(ACCESS_COOKIE)?.value)
  return verified && { user: verified.user }
})
