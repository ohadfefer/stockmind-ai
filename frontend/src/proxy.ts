import { NextRequest, NextResponse } from "next/server"
import { verifyAccessToken, verifyNewAccessToken } from "@/lib/auth/access-token"
import {
  AuthServiceError,
  refreshAccessToken,
  type AccessToken,
} from "@/lib/auth/auth-service"
import {
  ACCESS_COOKIE,
  clearSessionCookies,
  SESSION_COOKIE,
  setAccessCookie,
} from "@/lib/auth/cookies"
import { authUnavailable, unauthenticated } from "@/lib/http/problem"
import { isPublicApiRoute } from "@/lib/http/public-routes"

/** Pages open to everyone. Each sends a logged-in user on to the app itself. */
const PUBLIC_PAGES = new Set(["/", "/login", "/signup"])

/** Refresh this long before expiry, so a short auth-service outage goes unnoticed. */
const REFRESH_BEFORE_EXPIRY_MS = 5 * 60 * 1000

/** With a token that still works, don't hold the page up for a slow refresh. */
const EARLY_REFRESH_TIMEOUT_MS = 1500

type SessionState =
  | { status: "active"; refreshed?: AccessToken }
  | { status: "none" }
  /** Can't tell: the access token expired and auth-service didn't answer. */
  | { status: "unavailable" }

async function resolveSession(request: NextRequest): Promise<SessionState> {
  const sessionToken = request.cookies.get(SESSION_COOKIE)?.value
  if (!sessionToken) return { status: "none" }

  const current = await verifyAccessToken(request.cookies.get(ACCESS_COOKIE)?.value)
  if (current && current.expiresAt - Date.now() > REFRESH_BEFORE_EXPIRY_MS) {
    return { status: "active" }
  }

  try {
    const refreshed = await refreshAccessToken(
      sessionToken,
      current ? EARLY_REFRESH_TIMEOUT_MS : undefined,
    )
    await verifyNewAccessToken(refreshed.accessToken)
    return { status: "active", refreshed }
  } catch (err) {
    // Only a 401 means the session is over. Anything else is a fault on our side
    // and must not log the user out.
    if (err instanceof AuthServiceError && err.status === 401) return { status: "none" }
    console.error("[proxy] session refresh failed:", err)
    return { status: current ? "active" : "unavailable" }
  }
}

function respond(request: NextRequest, status: SessionState["status"]): NextResponse {
  const { pathname } = request.nextUrl
  if (status === "active" || PUBLIC_PAGES.has(pathname)) {
    // Forward the headers explicitly, so the page sees the updated cookies.
    return NextResponse.next({ request: { headers: request.headers } })
  }

  // An API path answers with problem+json; only a page navigation redirects. A
  // redirect would hand the client a 200 text/html that it then tries to parse
  // as JSON. Identical body to the route wrappers' unauthenticated(), so
  // apiRequest cannot tell the two apart.
  if (pathname.startsWith("/api/")) {
    return status === "unavailable" ? authUnavailable() : unauthenticated()
  }
  return NextResponse.redirect(new URL("/", request.url))
}

export async function proxy(request: NextRequest) {
  // Routes that need no session. The list lives in lib/http/public-routes so this
  // gate and check-route-auth.mjs read the same array and cannot drift. Exact
  // paths only: a prefix would exempt every future route in that subtree from
  // both, so the next one would ship publicly reachable without anyone making an
  // auth decision about it.
  if (isPublicApiRoute(request.nextUrl.pathname)) return NextResponse.next()

  const session = await resolveSession(request)
  const refreshed = session.status === "active" ? session.refreshed : undefined
  const hasStaleCookies =
    session.status === "none" &&
    (request.cookies.has(SESSION_COOKIE) || request.cookies.has(ACCESS_COOKIE))

  // Change the request's cookies for the page about to render, and the
  // response's cookies for the browser.
  if (refreshed) request.cookies.set(ACCESS_COOKIE, refreshed.accessToken)
  if (hasStaleCookies) request.cookies.delete([SESSION_COOKIE, ACCESS_COOKIE])

  const response = respond(request, session.status)
  if (refreshed) setAccessCookie(response, refreshed)
  if (hasStaleCookies) clearSessionCookies(response)
  return response
}

export const config = {
  matcher: [
    "/((?!_next/static|_next/image|favicon.ico|sitemap.xml|robots.txt|sw.js|manifest.webmanifest|icons/|onboarding/interests/|apple-touch-icon.png|apple-icon.png|logo.svg|icon.svg).*)",
  ],
}
