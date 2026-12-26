import { apiSend, json } from "@/actions/http"

// A 401 here means a wrong password, not an expired session, so it must reach the
// form instead of reloading the login page.
const options = { method: "POST", redirectOnAuthFailure: false }

export async function logIn(email: string, password: string): Promise<void> {
  await apiSend("/api/session", { ...options, ...json({ email, password }) })
}

export async function signUp(email: string, password: string): Promise<void> {
  await apiSend("/api/registrations", { ...options, ...json({ email, password }) })
}

export async function logOut(): Promise<void> {
  await apiSend("/api/session", { method: "DELETE" })
}
