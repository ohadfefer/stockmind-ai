import type { Metadata } from "next"
import { redirect } from "next/navigation"
import { CredentialsForm } from "@/components/auth/credentials-form"
import { safeReturnTo } from "@/lib/auth/return-to"
import { getSession } from "@/lib/auth/session"

export const metadata: Metadata = { title: "Log in - StockMind AI" }

export default async function LoginPage({
  searchParams,
}: {
  searchParams: Promise<{ returnTo?: string | string[] }>
}) {
  const destination = safeReturnTo((await searchParams).returnTo)
  if (await getSession()) redirect(destination)

  return <CredentialsForm mode="login" destination={destination} />
}
