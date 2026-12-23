# auth-service

The authentication service for StockMind AI: a Spring Boot application that will own credentials, sessions and token signing in place of Auth0. It is under construction; the frontend still uses Auth0.

Only the Next.js server calls it, never a browser. Every endpoint except the health check requires the shared key in an `X-Service-Key` header.

| Endpoint | Purpose |
|---|---|
| `GET /actuator/health` | Liveness check, public |

Errors are RFC 9457 `application/problem+json` with a stable `code`, the same shape the frontend's API uses. A missing or wrong service key is a 403 (`invalid_service_key`), so that a 401 always refers to the user's own credentials or session.

## Run locally

Requires JDK 25. Maven comes with the wrapper.

```bash
cd auth-service
cp .env.example .env.local   # then set AUTH_SERVICE_KEY
./mvnw spring-boot:run       # http://localhost:8081
./mvnw verify                # tests
```

## Run in Docker

```bash
docker build -t stockmind-auth .
docker run --rm -m 512m -p 8081:8081 --env-file .env.local stockmind-auth
```

## Configuration

| Variable | Description |
|---|---|
| `AUTH_SERVICE_KEY` | Required, at least 32 characters. Shared with the Next.js app |
| `PORT` | Optional, defaults to 8081 |
