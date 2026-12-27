import { createHash, generateKeyPairSync, randomBytes } from "node:crypto"

const PORT = 8081
const url = `http://localhost:${PORT}`

/** Where Playwright checks that auth-service is up. Public, and doesn't touch the database. */
export const AUTH_SERVICE_HEALTH_URL = `${url}/actuator/health`

/**
 * The environment for the two servers a run starts: auth-service and the Next.js
 * app that calls it. The keys they share are new on every run, so there are none
 * to store in CI, and a token from a test run is worthless anywhere else.
 */
export function createAuthEnv(e2eDatabaseUrl: string, authDbPassword: string) {
  const serviceKey = randomBytes(32).toString("hex")
  const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 })
  const { e, n } = publicKey.export({ format: "jwk" })
  // auth-service puts the key's RFC 7638 thumbprint in every token's header:
  // exactly these members, in this order, without spaces.
  const kid = createHash("sha256")
    .update(JSON.stringify({ e, kty: "RSA", n }))
    .digest("base64url")

  return {
    authService: {
      PORT: String(PORT),
      // With the "test" profile auth-service ignores its own .env.local, so it
      // can't end up on the development database.
      SPRING_PROFILES_ACTIVE: "test",
      SPRING_DATASOURCE_URL: toJdbcUrl(e2eDatabaseUrl),
      SPRING_DATASOURCE_USERNAME: "auth_service",
      SPRING_DATASOURCE_PASSWORD: authDbPassword,
      AUTH_SERVICE_KEY: serviceKey,
      AUTH_JWT_PRIVATE_KEY: privateKey
        .export({ type: "pkcs8", format: "der" })
        .toString("base64"),
    },
    app: {
      AUTH_SERVICE_URL: url,
      AUTH_SERVICE_KEY: serviceKey,
      AUTH_JWT_PUBLIC_JWKS: JSON.stringify({
        keys: [{ kty: "RSA", alg: "RS256", use: "sig", kid, e, n }],
      }),
    },
  }
}

/**
 * The same database as the app's, so the two can't point at different branches.
 * Without "-pooler", because auth-service keeps its own pool.
 */
function toJdbcUrl(databaseUrl: string): string {
  const { hostname, pathname } = new URL(databaseUrl)
  const host = hostname.replace("-pooler.", ".")
  return `jdbc:postgresql://${host}${pathname}?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`
}
