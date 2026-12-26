import type { Metadata } from "next"
import { redirect } from "next/navigation"
import { CredentialsForm } from "@/components/auth/credentials-form"
import { getSession } from "@/lib/auth/session"

export const metadata: Metadata = { title: "Sign up - StockMind AI" }

export default async function SignupPage() {
  if (await getSession()) redirect("/dashboard")

  return <CredentialsForm mode="signup" destination="/onboarding" />
}
