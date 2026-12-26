"use client"

import { useState } from "react"
import { Play } from "lucide-react"
import { toast } from "sonner"
import { logIn } from "@/actions/auth"
import { ApiError } from "@/actions/http"
import { Spinner } from "@/components/ui/spinner"

// Shared recruiter demo account. The password is public on purpose.
const DEMO_EMAIL = "demo@getstockmind.com"
const DEMO_PASSWORD = "demouser1!"

export function DemoLogin() {
  const [loading, setLoading] = useState(false)

  async function handleClick() {
    setLoading(true)
    try {
      await logIn(DEMO_EMAIL, DEMO_PASSWORD)
      window.location.assign("/dashboard")
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "Couldn't open the demo. Try again.")
      setLoading(false)
    }
  }

  return (
    <div className="flex w-full max-w-sm flex-col gap-3">
      <button
        type="button"
        onClick={handleClick}
        disabled={loading}
        className="border-primary/40 bg-primary/5 text-foreground hover:bg-primary/10 flex items-center justify-center gap-2 rounded-lg border px-4 py-3 text-sm font-semibold transition-colors disabled:opacity-50"
      >
        {loading ? <Spinner /> : <Play className="h-4 w-4" />}
        Explore the live demo
      </button>

      <p className="text-muted-foreground text-center text-xs">
        One click, no account needed.
      </p>
    </div>
  )
}
