"use client"

import { useState, type FormEvent } from "react"
import Link from "next/link"
import { ApiError } from "@/actions/http"
import { logIn, signUp } from "@/actions/auth"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Label } from "@/components/ui/label"
import { Spinner } from "@/components/ui/spinner"

const COPY = {
  login: {
    title: "Welcome back",
    subtitle: "Log in to your StockMind AI account.",
    submit: "Log in",
    switchPrompt: "Don't have an account?",
    switchLabel: "Sign up",
    switchHref: "/signup",
  },
  signup: {
    title: "Create your account",
    subtitle: "Start researching stocks with AI.",
    submit: "Sign up",
    switchPrompt: "Already have an account?",
    switchLabel: "Log in",
    switchHref: "/login",
  },
}

interface CredentialsFormProps {
  mode: "login" | "signup"
  /** A path on this site. The page validates it before passing it here. */
  destination: string
}

export function CredentialsForm({ mode, destination }: CredentialsFormProps) {
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(false)
  const copy = COPY[mode]
  const isSignup = mode === "signup"

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const email = String(form.get("email"))
    const password = String(form.get("password"))

    setLoading(true)
    setError("")
    try {
      await (isSignup ? signUp(email, password) : logIn(email, password))
      // A full page load, so nothing the router cached while logged out is reused.
      window.location.assign(destination)
    } catch (err) {
      setError(
        err instanceof ApiError ? err.message : "Something went wrong. Please try again.",
      )
      setLoading(false)
    }
  }

  return (
    <div className="w-full max-w-md px-4 py-8">
      <div className="rounded-2xl border border-border bg-card p-8 text-card-foreground shadow-sm">
        <h1 className="text-2xl font-bold tracking-tight">{copy.title}</h1>
        <p className="mt-2 text-sm text-muted-foreground">{copy.subtitle}</p>

        {/* method="post" only matters if the form is submitted before React has
            loaded: the default, GET, would put the password in the URL. */}
        <form method="post" onSubmit={handleSubmit} className="mt-8 space-y-4">
          <div className="space-y-2">
            <Label htmlFor="email">Email</Label>
            <Input
              id="email"
              name="email"
              type="email"
              autoComplete="username"
              maxLength={254}
              required
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor="password">Password</Label>
            <Input
              id="password"
              name="password"
              type="password"
              autoComplete={isSignup ? "new-password" : "current-password"}
              minLength={isSignup ? 8 : undefined}
              maxLength={64}
              aria-describedby={isSignup ? "password-hint" : undefined}
              required
            />
            {isSignup && (
              <p id="password-hint" className="text-xs text-muted-foreground">
                8 to 64 characters
              </p>
            )}
          </div>

          {error && (
            <p role="alert" className="text-sm text-destructive">
              {error}
            </p>
          )}

          <Button type="submit" disabled={loading} className="w-full">
            {loading && <Spinner />}
            {copy.submit}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-muted-foreground">
          {copy.switchPrompt}{" "}
          <Link
            href={copy.switchHref}
            className="font-medium text-foreground underline-offset-4 hover:underline"
          >
            {copy.switchLabel}
          </Link>
        </p>
      </div>
    </div>
  )
}
