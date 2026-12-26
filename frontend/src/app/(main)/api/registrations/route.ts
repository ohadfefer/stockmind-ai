import { signUp } from "@/lib/auth/auth-service"
import { startSession } from "@/lib/auth/start-session"
import { withoutSession } from "@/lib/http/with-auth"

/**
 * Sign up with `{email, password}`. This only creates the login; the app's own
 * users row, and the "signup" audit entry that needs it, come from
 * POST /api/onboarding.
 */
export const POST = withoutSession((request) => startSession(request, signUp))
