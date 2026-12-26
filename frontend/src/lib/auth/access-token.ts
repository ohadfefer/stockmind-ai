import { createLocalJWKSet, errors, jwtVerify } from "jose"

const ISSUER = "https://getstockmind.com"

export interface SessionUser {
  /** The auth-service user id, a UUID. Stored on the app's users row as auth_id. */
  sub: string
  email: string
}

export interface VerifiedAccessToken {
  user: SessionUser
  /** Milliseconds since the epoch. */
  expiresAt: number
}

let publicKeys: ReturnType<typeof createLocalJWKSet> | undefined

function getPublicKeys() {
  if (!publicKeys) {
    const jwks = process.env.AUTH_JWT_PUBLIC_JWKS
    if (!jwks) throw new Error("AUTH_JWT_PUBLIC_JWKS is not set in environment")
    publicKeys = createLocalJWKSet(JSON.parse(jwks))
  }
  return publicKeys
}

/**
 * Checks the signature, issuer and expiry of a JWT from auth-service. The public
 * key comes from the environment, so this makes no network call. Returns null for
 * a token that isn't valid; missing or malformed configuration throws.
 */
export async function verifyAccessToken(
  token: string | undefined,
): Promise<VerifiedAccessToken | null> {
  if (!token) return null
  const keys = getPublicKeys()
  try {
    const { payload } = await jwtVerify(token, keys, {
      issuer: ISSUER,
      // Pinned, so the token's own header can't choose how it gets checked.
      algorithms: ["RS256"],
      requiredClaims: ["sub", "exp"],
    })
    if (!payload.sub || !payload.exp || typeof payload.email !== "string") return null
    return {
      user: { sub: payload.sub, email: payload.email },
      expiresAt: payload.exp * 1000,
    }
  } catch (err) {
    if (err instanceof errors.JOSEError) return null
    throw err
  }
}

/**
 * Checks a token auth-service has just issued. Failing here means the two sides
 * have different keys. Unchecked, that would look like a login that works and then
 * lands back on the landing page.
 */
export async function verifyNewAccessToken(token: string): Promise<VerifiedAccessToken> {
  const verified = await verifyAccessToken(token)
  if (!verified) {
    throw new Error("Can't verify a new access token: AUTH_JWT_PUBLIC_JWKS doesn't match auth-service")
  }
  return verified
}
