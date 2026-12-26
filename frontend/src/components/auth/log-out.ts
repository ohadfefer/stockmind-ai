import { toast } from "sonner"
import { logOut } from "@/actions/auth"

/** Ends the session and leaves for the landing page. Shows its own progress and errors. */
export async function logOutAndLeave(): Promise<void> {
  const pending = toast.loading("Logging out…")
  try {
    await logOut()
    // A full page load, so no page the router cached for this user stays behind.
    window.location.assign("/")
  } catch {
    toast.error("Couldn't log out. Please try again.", { id: pending })
  }
}
