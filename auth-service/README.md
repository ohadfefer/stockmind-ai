# auth-service

The authentication service for StockMind AI: a Spring Boot application that owns credentials, sessions and token signing. It is being built to replace Auth0; until the cutover, the frontend still uses Auth0.

```
Browser ──▶ Next.js (UI, cookies) ──service key──▶ auth-service ──▶ Postgres, schema "auth"
```

Only the Next.js server calls it, never a browser. Every endpoint except the health check requires the shared key in an `X-Service-Key` header.

## API

| Endpoint | Purpose | Success |
|---|---|---|
| `POST /v1/users` | Sign up with `{email, password}` | 201, same body as login |
| `POST /v1/sessions` | Log in with `{email, password}` | 201 `{accessToken, accessExpiresAt, sessionToken}` |
| `POST /v1/sessions/refresh` | Exchange the session token for a new access token | 200 `{accessToken, accessExpiresAt}` |
| `DELETE /v1/sessions/current` | Log out | 204 |
| `GET /actuator/health` | Liveness check, public | 200 |

Signup and login also need the browser's address in `X-Client-IP`, for rate limiting. Refresh and logout take the session token as `Authorization: Bearer <token>`.

Errors are RFC 9457 `application/problem+json` with a stable `code`, the same shape the frontend's API uses:

| Status | `code` | Meaning |
|---|---|---|
| 400 | `invalid_request` | Malformed or invalid input; `detail` explains it |
| 401 | `invalid_credentials` | Wrong email or password; it doesn't say which |
| 401 | `unauthenticated` | The session expired or was ended |
| 403 | `invalid_service_key` | The caller isn't the Next.js server. Not a 401, so a misconfigured key can't log users out |
| 409 | `email_taken` | The email already has an account |
| 429 | `too_many_attempts` | Rate limited; see `Retry-After` |

## How it works

- **Two tokens.** The access token is a JWT (RS256, 15 minutes) that the frontend verifies with the public key, without a network call. The session token is 256 random bits, and only its SHA-256 hash is stored. A session lasts 7 days without use and 30 days at most.
- **Session tokens don't rotate.** Replacing the token on every refresh would make parallel requests from one browser log each other out.
- **Logging out** ends the session right away. An access token that was already issued stays valid until it expires, 15 minutes at most.
- **Passwords** are hashed with bcrypt through Spring Security's delegating encoder, which stores the algorithm with each hash so it can be changed later.
- **Rate limits** always include the client's address and never apply to an account alone. The demo account's password is public, so an account-wide lock would let anyone lock the demo.
- **Least privilege.** The service connects as `auth_service`, a role that can only use the `auth` schema. The tables are created by [`migrations/029_create_auth_schema.sql`](../migrations/029_create_auth_schema.sql).

## Run locally

Requires JDK 25. Maven comes with the wrapper. The tests also need Docker: they run against a real Postgres built from the migration files.

```bash
cd auth-service
cp .env.example .env.local   # then fill it in
./mvnw spring-boot:run       # http://localhost:8081
./mvnw verify                # tests
```

## Run in Docker

```bash
docker build -t stockmind-auth .
docker run --rm -m 512m -p 8081:8081 --env-file .env.local stockmind-auth
```

## Configuration

The service refuses to start if a required value is missing, and never prints the secrets.

| Variable | Description |
|---|---|
| `AUTH_SERVICE_KEY` | Required, at least 32 characters. Shared with the Next.js app |
| `AUTH_JWT_PRIVATE_KEY` | Required. RSA key as base64 PKCS#8. `java scripts/GenerateKeys.java` prints one, with the matching public key for the frontend |
| `SPRING_DATASOURCE_URL` | Required. JDBC URL of the direct (non-pooler) Postgres host |
| `SPRING_DATASOURCE_USERNAME` | `auth_service` |
| `SPRING_DATASOURCE_PASSWORD` | That role's password |
| `PORT` | Optional, defaults to 8081 |
