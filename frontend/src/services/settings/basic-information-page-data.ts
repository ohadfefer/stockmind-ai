import { redirect } from "next/navigation"
import { getSession } from "@/lib/auth/session"
import { getUserDetailsByAuthId, type UserDetails } from "@/services/user-service"

export interface BasicInformationPageData {
  detailsPromise: Promise<UserDetails>
}

// Logs with context then rethrows so the promise still rejects and the
// section error boundary renders a retryable state.
function logAndRethrow(label: string) {
  return (err: unknown): never => {
    console.error(`${label}:`, err)
    throw err
  }
}

async function loadDetails(authId: string): Promise<UserDetails> {
  const details = await getUserDetailsByAuthId(authId)
  // Rejects rather than resolving null: the (main) layout already sends anyone
  // without a finished onboarding back to /onboarding, so by the time this runs
  // a missing row is a data problem for the error boundary to show.
  if (!details) throw new Error(`no users row for auth id ${authId}`)
  return details
}

/**
 * Resolves the page's only blocking concern — the auth redirect — then hands
 * back the details as a streamable promise so the settings shell paints before
 * Neon answers. Same shape as loadStrategyPageData.
 */
export async function loadBasicInformationPageData(): Promise<BasicInformationPageData> {
  const session = await getSession()
  if (!session) redirect("/login")

  const detailsPromise = loadDetails(session.user.sub).catch(
    logAndRethrow("basic information details failed"),
  )

  return { detailsPromise }
}
