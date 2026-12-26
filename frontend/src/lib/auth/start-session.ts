import { after, type NextResponse } from "next/server"
import { verifyNewAccessToken } from "@/lib/auth/access-token"
import {
  AuthServiceError,
  type Credentials,
  type SessionTokens,
} from "@/lib/auth/auth-service"
import { setSessionCookies } from "@/lib/auth/cookies"
import {
  authUnavailable,
  invalid,
  noContent,
  problem,
  unsupportedMediaType,
} from "@/lib/http/problem"
import { readJsonBody } from "@/lib/http/read-json-body"
import { getClientIp } from "@/lib/request-ip"

/**
 * The shared body of login and signup: read the credentials, hand them to
 * auth-service, and turn its answer into cookies or a problem+json error.
 * `onSuccess` runs after the response is sent.
 */
export async function startSession(
  request: Request,
  authenticate: (credentials: Credentials, clientIp: string) => Promise<SessionTokens>,
  onSuccess?: (authId: string) => Promise<void>,
): Promise<NextResponse> {
  // Another site's form can't send JSON without a CORS preflight, which this app
  // never approves. Without this check it could log a visitor in to an account
  // of its choosing.
  const contentType = request.headers.get("content-type")?.split(";")[0].trim()
  if (contentType?.toLowerCase() !== "application/json") {
    return unsupportedMediaType("Send the request as application/json.")
  }

  const body = await readJsonBody<{ email?: unknown; password?: unknown }>(request)
  if (typeof body?.email !== "string" || typeof body.password !== "string") {
    return invalid("Email and password are required")
  }

  try {
    const tokens = await authenticate(
      { email: body.email.trim(), password: body.password },
      getClientIp(request) ?? "unknown",
    )
    const { user } = await verifyNewAccessToken(tokens.accessToken)

    const response = noContent()
    setSessionCookies(response, tokens)
    if (onSuccess) after(() => onSuccess(user.sub))
    return response
  } catch (err) {
    return toProblem(err)
  }
}

function toProblem(err: unknown): NextResponse {
  if (err instanceof AuthServiceError) {
    switch (err.code) {
      case "invalid_credentials":
        return problem(401, err.code, "Wrong email or password")
      case "email_taken":
        return problem(409, err.code, "An account with this email already exists")
      case "invalid_request":
        return invalid(err.detail ?? "Check your email and password")
      case "too_many_attempts": {
        const response = problem(
          429,
          err.code,
          "Too many attempts",
          "Too many attempts. Wait a few minutes and try again.",
        )
        if (err.retryAfter) response.headers.set("Retry-After", err.retryAfter)
        return response
      }
    }
  }
  console.error("[auth] login or signup failed:", err)
  return authUnavailable()
}
