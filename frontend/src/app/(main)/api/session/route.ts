import { cookies } from "next/headers"
import { after } from "next/server"
import { logIn, logOut } from "@/lib/auth/auth-service"
import { clearSessionCookies, SESSION_COOKIE } from "@/lib/auth/cookies"
import { getSession } from "@/lib/auth/session"
import { startSession } from "@/lib/auth/start-session"
import { noContent } from "@/lib/http/problem"
import { withoutSession } from "@/lib/http/with-auth"
import { getClientIp } from "@/lib/request-ip"
import { getDefaultAccountId } from "@/services/account/account-service"
import { logAudit } from "@/services/audit-log-service"
import { getUserIdByAuth0Id } from "@/services/user-service"

async function logAuthEvent(
  action: "login" | "logout",
  authId: string,
  ipAddress: string | null,
): Promise<void> {
  const userId = await getUserIdByAuth0Id(authId)
  // Someone who hasn't finished onboarding has no users row to log against.
  if (!userId) return
  const accountId = await getDefaultAccountId(userId)
  await logAudit({ userId, accountId, action, ipAddress })
}

/** Log in with `{email, password}`. */
export const POST = withoutSession((request) =>
  startSession(request, logIn, (authId) =>
    logAuthEvent("login", authId, getClientIp(request)),
  ),
)

/**
 * Log out. Always clears the cookies, even if auth-service can't be reached: the
 * user asked to be logged out of this browser, and the copy of the session left
 * in the database expires on its own.
 */
export const DELETE = withoutSession(async (request) => {
  const sessionToken = (await cookies()).get(SESSION_COOKIE)?.value
  const session = await getSession()

  if (sessionToken) {
    try {
      await logOut(sessionToken)
    } catch (err) {
      console.error("[auth] could not end the session in auth-service:", err)
    }
  }
  if (session) {
    after(() => logAuthEvent("logout", session.user.sub, getClientIp(request)))
  }

  const response = noContent()
  clearSessionCookies(response)
  return response
})
