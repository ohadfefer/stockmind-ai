const DEFAULT_PATH = "/dashboard"

/**
 * Where to go after logging in. The value comes from the URL, so anyone can put
 * anything in it: only a path on this site is accepted, or a link to our login
 * page could send people on to another site.
 */
export function safeReturnTo(value: unknown): string {
  if (typeof value !== "string" || !value.startsWith("/")) return DEFAULT_PATH
  // Let the URL parser decide, since browsers read "//host", "/\host" and
  // "/<tab>/host" all as another site.
  const base = "http://same-site.invalid"
  if (!URL.canParse(value, base)) return DEFAULT_PATH
  const url = new URL(value, base)
  if (url.origin !== base || url.pathname.startsWith("//")) return DEFAULT_PATH
  return url.pathname + url.search + url.hash
}
