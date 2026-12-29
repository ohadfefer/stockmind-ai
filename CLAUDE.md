# CLAUDE.md

## Project Overview

StockMind AI is an AI-powered stock research dashboard built on a simulated mini-brokerage. Users explore live market data, place simulated trades, track portfolio P&L, manage watchlists, set price alerts (delivered via Web Push), chat with an AI assistant, and upgrade to a Pro plan. It's installable as a PWA and deployed on Vercel. It ran on AWS ECS Fargate from June to November 2026; the `Dockerfile`, the archived `deploy.yml` and the README's "Previous deployment: AWS" section are kept on purpose (the repo is recruiter-facing) — don't delete them.

`README.md` holds the exhaustive docs (full API reference, DB schema, env-var tables, deployment). Keep this file as the concise agent cheat-sheet.

**This is the `auth-service` branch, a showcase that is never merged.** It replaces Auth0 with a Spring Boot service in `auth-service/`, and runs only locally and in CI. Production is deployed from `master` and keeps Auth0, so never apply migrations `029`/`030` to the production database, and leave the Auth0 tenant and the `AUTH0_*` values in Vercel and GitHub alone.

## Commands

App commands run from the `frontend/` directory:

```bash
cd frontend
npm run dev      # Dev server (Next.js on localhost:3000)
npm run build    # Production build (runs prebuild → scripts/check-route-auth.mjs first)
npm run start    # Run the production build
npm run lint     # ESLint
npm run test:e2e # Playwright end-to-end tests (test:e2e:ui for the interactive runner)
```

The app needs `auth-service` running to log in. From `auth-service/` (JDK 25, Maven through the wrapper):

```bash
./mvnw spring-boot:run  # http://localhost:8081
./mvnw verify           # JUnit tests against a throwaway Postgres (needs Docker running)
```

End-to-end tests live in `frontend/e2e/` (`@playwright/test`, Chromium). `test:e2e` starts its own `auth-service` on :8081 and its own `next dev` on :3000 with `DATABASE_URL` set to `E2E_DATABASE_URL`, which logs in to the `e2e` Neon branch as `e2e_runner`, so tests never touch the production database. `e2e/auth-service.ts` makes the keys the two share, new for every run, and points the service at the same branch as `auth_service`. Stop your own two servers first: Playwright refuses to reuse one, and Next 16 allows only one `next dev` per folder anyway. `playwright.config.ts` refuses to run if `E2E_DATABASE_URL` is missing, logs in as any role but `e2e_runner`, or points at the same endpoint as `DATABASE_URL`, or if `E2E_AUTH_DB_PASSWORD` is missing. The `setup` project (`e2e/auth.setup.ts`) logs in once per run as `E2E_EMAIL` through `/login` and saves the session to `playwright/.auth/user.json` (gitignored: a live session cookie). Every other test starts from that session, except `logged-out.spec.ts` and `logout.spec.ts`, which start with an empty `storageState`; the second logs in for a session of its own, because logging out ends the session the others share. The data-changing specs (`watchlist`, `trading`, `alerts`, `settings`) each use their own symbol or resource so they can run in parallel, and undo their writes through the API in `beforeEach`/`afterEach`. `trading.spec.ts` deposits $10,000 when the test user's cash is under $1,000 (deposits are limited to one per 72 h). `alerts.spec.ts` stubs `PushManager.prototype.subscribe`, because creating an alert first subscribes the browser to push. `.github/workflows/e2e.yml` runs the suite on every push to this branch, next to a job for `auth-service`'s JUnit tests (`master` has its own version, for pull requests). The `e2e` job queues in one `e2e` concurrency group because every run shares the test user. It gets only the secrets the tested pages need (no Redis, xAI, Stripe, FMP, VAPID or QStash) and uploads no report or trace, since the repo is public; a spec that needs another one has to be added there too.

## Architecture

- **Framework**: Next.js 16 (App Router), React 19, TypeScript
- **Styling**: Tailwind CSS v4 with CSS variables for theming
- **UI**: shadcn/ui (new-york style, Radix primitives, Lucide icons); charts via Recharts
- **Auth**: `auth-service/` — Spring Boot 4 / Spring Security 7, Java 25 — owns passwords, sessions and token signing; the app verifies its JWTs with `jose`
- **Database**: Neon Serverless Postgres (`@neondatabase/serverless`), project `icy-bar-05201403` in `aws-us-east-1` — the same region as the Vercel functions (`iad1`, pinned in `frontend/vercel.json`); keep them together, since every query is a network round trip
- **Market data**: Finnhub (primary — quotes, search, profiles, news) + FMP (free plan — the dashboard's index bar)
- **AI**: xAI Grok via the Vercel AI SDK (`ai` + `@ai-sdk/xai`) — assistant + portfolio review
- **Payments**: Stripe (Checkout, webhooks) for Pro subscriptions
- **Cache**: Upstash Redis (`@upstash/redis`, REST) holds the shared market-data cache — quotes, profiles, market status, the index bar
- **Jobs / webhooks**: Upstash QStash (signed) drives the alert checker and daily position snapshots
- **Push**: `web-push` + VAPID keys, delivered through the PWA service worker
- **Hosting** (production, from `master`): Vercel (Git integration — production from `master`, previews for PRs; Fluid compute; root directory `frontend`). DNS stays on Cloudflare, DNS-only. GitHub Actions runs only the e2e gate; `deploy.yml` is the archived ECS pipeline, manual-only (see README → Deployment)
- **Path alias**: `@/*` maps to `frontend/src/*`

### Project Structure

```
auth-service/             # Spring Boot service (com.getstockmind.auth); its README has the API and config
frontend/src/
├── proxy.ts              # Next.js 16 proxy: session refresh, route protection
├── app/
│   ├── layout.tsx        # Root layout (service-worker registration, Analytics)
│   ├── manifest.ts       # PWA manifest (served at /manifest.webmanifest)
│   ├── page.tsx          # Public landing at / (root layout only; redirects logged-in users to /dashboard)
│   ├── (auth)/           # Centered layout: login, signup, onboarding
│   └── (main)/           # App shell (sidebar + header)
│       ├── dashboard/ portfolio/ watchlist/ news/ account/ settings/ conversation/
│       ├── details/[symbol]/
│       └── api/          # Route handlers (see README → API Documentation)
├── components/
│   ├── ui/               # shadcn/ui primitives (do not manually edit)
│   ├── pwa/              # Service-worker registration + iOS install hint
│   ├── profile/          # Investing-profile options + choice cards, shared by onboarding and settings/strategy
│   └── ...               # Feature dirs: dashboard/, portfolio/, watchlist/, details/, alerts/, account/, settings/
├── actions/              # Client-side API calls (see convention below); http.ts is the shared client
├── services/             # Server-side data fetching (subdirs: ai/, alerts/, dashboard/, position/, settings/, stripe/)
├── hooks/                # Custom hooks (use-mobile, use-notifications, use-toast)
└── lib/                  # db, redis, finnhub, fmp, format, symbol, push-endpoint, utils
    ├── auth/             # auth-service.ts (client), session.ts (getSession), access-token, cookies, start-session, return-to
    └── http/             # problem.ts, with-auth.ts, public-routes.ts, read-json-body.ts, ai-budget.ts

public/sw.js              # Minimal service worker (Web Push only; no asset caching)
scripts/check-route-auth.mjs  # prebuild gate: every API method must use an auth wrapper
```

### Migrations

Plain `.sql` files in `/migrations/` (`001`…`030`; there is no `009` — a numbering gap, never a file) document the mini-brokerage schema. They're run manually against Neon (psql or the Neon SQL editor) and serve as the schema of record. Add new files with the next numeric prefix; never edit an already-applied migration. Apply each new one to the `e2e` branch first, run `npm run test:e2e`, then apply it to production (except `029` and `030`, which belong to this branch and stop at `e2e`). Don't "Reset from parent" the `e2e` branch to catch it up: a reset copies production's roles over the branch and deletes `e2e_runner`, the branch-only role `E2E_DATABASE_URL` logs in as, along with the `auth` schema and the `auth_service` role, and copies every user's data back onto a branch that holds only the test user's. The suite must not use `neondb_owner`, because a child branch copies production's password for it.

### Route Groups & Layouts

- **`app/page.tsx`** — the public landing at `/` (top-level, root layout only — no sidebar/header). Redirects logged-in users to `/dashboard`.
- **`(auth)`** — login, signup, onboarding. Centered layout, no sidebar/header.
- **`(main)`** — app shell (sidebar + header). Every page here requires a session.

Route groups don't affect URLs (e.g., `(main)/portfolio/page.tsx` serves `/portfolio`).

### Authentication Flow

Browsers talk only to Next.js, which calls `auth-service` with a shared key (`lib/auth/`, `proxy.ts`). README → Auth service has the design and its reasons:

1. `/login` and `/signup` post to `POST /api/session` and `POST /api/registrations`. Both go through `startSession`, which calls `auth-service` and sets two HttpOnly cookies: `sm_access` (a 15-minute JWT) and `sm_session` (the session token). Production builds prefix both with `__Host-`.
2. `proxy.ts` verifies the JWT with the public key from the environment, so a normal request makes no network call. With under 5 minutes left it exchanges the session token for a new JWT and sets it on both the request and the response. Pages and handlers then just call `getSession()` from `lib/auth/session.ts`.
3. Only a **401** from `auth-service` ends a session and clears the cookies. Any other failure keeps them: a JWT that still works carries on, an expired one gets `503 auth_unavailable` on `/api/*`.
4. An unauthenticated **page** navigation redirects to `/` (the public landing); an unauthenticated **`/api/*`** request gets `401 application/problem+json` — the same `unauthenticated()` body a handler returns, so a client can't tell the two apart. The API allowlist is `isPublicApiRoute` from `lib/http/public-routes.ts` (exact paths only, no prefixes).
5. Signup → `/onboarding` (collect name + profile) → `POST /api/onboarding`, which creates the `users` row and stores the JWT's `sub` in `users.auth_id`. Never link an existing row by email: signup doesn't prove who owns the address.
6. Logout is `DELETE /api/session`, not a link: it deletes the session in `auth-service` and clears the cookies.

### Environment Variables

Local dev reads `frontend/.env.local` (gitignored — never commit). In production they are Vercel environment variables (Production scope); `NEXT_PUBLIC_VAPID_PUBLIC_KEY` is inlined at build time, so changing it needs a redeploy. Full table in README → Environment Variables. Keys span: app (`APP_BASE_URL`), auth (`AUTH_SERVICE_URL`, `AUTH_SERVICE_KEY`, `AUTH_JWT_PUBLIC_JWKS`; in production `AUTH0_*` instead), Neon (`DATABASE_URL`), market data (`FINNHUB_API_KEY`, `FMP_API_KEY`), AI (`XAI_API_KEY`), QStash (`QSTASH_*` — all three jobs verify its signature; `CRON_SECRET` is no longer read), Upstash Redis (`UPSTASH_REDIS_REST_URL`, `UPSTASH_REDIS_REST_TOKEN`), Web Push (`NEXT_PUBLIC_VAPID_PUBLIC_KEY` [build-time], `VAPID_PRIVATE_KEY`), Stripe (`STRIPE_*`), and the local-only e2e keys (`E2E_DATABASE_URL`, `E2E_AUTH_DB_PASSWORD`, `E2E_EMAIL`, `E2E_PASSWORD`). `auth-service` reads its own gitignored `auth-service/.env.local` (see its README).

### Conventions

**Services** — Server-side data-fetching functions live in `src/services/<domain>-service.ts` (or a domain subdir), not in page files. Page components import from services and focus only on rendering.

**Actions** — Client-side API calls (POST, DELETE, etc.) live in `src/actions/<domain>.ts` as named functions (e.g., `addStock`, `createAlert`, `submitOrder`). Components import from actions instead of using inline `fetch` calls. Actions call `apiFetch`/`apiSend`/`apiRequest` from `actions/http.ts`, never bare `fetch` — that client parses problem+json into a thrown `ApiError` and routes 401 / `onboarding_required` to the right page.

**Route handlers** — The API is resource-shaped: plural collections, ids in the path, the method as the verb. Every exported method wraps itself in `withAuth`, `withUser` or `withAccount` (`lib/http/with-auth.ts`; login, logout and signup use `withoutSession`), and errors go through the `lib/http/problem.ts` helpers so every response shares one RFC 9457 shape. Whether a handler provisions an account is decided by the **resolver, not the wrapper**: `withAccount` and `getAccountDetails` both go through `getOrCreateDefaultAccount` and write; `getDefaultAccountId` returns `null` instead. Reads on a poll or a mount must use that last one — `/api/missed-alerts`, `/api/transfers/cooldown` and the push-subscription `GET` all do, because provisioning on a 60s timer would conjure an account and a watchlist for a user who never asked for one. `GET /api/watchlists` and both `/api/portfolio/*` reads provision deliberately: that is how a first-visit user gets their default list and balance. `npm run prebuild` fails the build on any method that skips a wrapper. Full reference in README → API Documentation.

**Database** — `lib/db.ts` offers two ways in. `getDb()` is the default: `neon()` over HTTP, stateless, one statement per call — use it for everything unless statements must commit together. `withTransaction(async (sql) => …)` holds a pooled WebSocket session open for a real `BEGIN … COMMIT` at SERIALIZABLE, retrying the whole callback on a 40001/40P01 abort; it exists for pipelines where a later statement needs a value an earlier one returned, like `POST /api/orders/[id]/executions`. Services in an atomic path take an `SqlTag` parameter instead of calling `getDb()` themselves, so the same SQL runs under either driver. Two rules for the callback: no network I/O inside it (a held transaction pins a PgBouncer server slot), and never catch a query error and continue (Postgres refuses every command after one until `ROLLBACK`, so the `COMMIT` silently becomes a rollback). Cache invalidation, audit logging and anything else non-transactional goes after the commit. `DATABASE_URL` must stay the `-pooler` host.

**Caching** — The market-data cache (`services/stock/quote-cache.ts`, plus the dashboard's FMP index bar in `services/dashboard/index-service.ts`) lives in Upstash Redis via `lib/redis.ts`, shared by every request and every function instance. Never call `getRedis()` directly: go through `redisTry(label, op)`, which turns any failure into `undefined` so the caller treats it as a miss and hits the source (Finnhub, or FMP for the index bar) — nothing cached is a source of truth, and the app must run with Redis unset or dead (`null` means "key not found", not a failure). Freshness is decided in app code from a timestamp in the entry, never from the key's `EX`: `fetchedAt` in quote-cache, `checkedAt` (the last refresh attempt, so failures back off) for the index bar. In quote-cache the `EX` is only a GC ceiling, deliberately much longer, because the closed-market rule turns on the entry's `marketWasOpen` and not just its age, and because the stale-on-Finnhub-error fallback needs the entry to outlive its freshness; the index bar's `EX` equals its 24 h stale-fallback limit. The in-flight promises stay process-local — a pending promise can't go through Redis. Keys, TTLs and the reasoning in README → Caching.

**Serverless** — Every route runs as a Vercel function (Fluid compute, 300 s limit), not a long-lived server. Work after the response goes in `after()` from `next/server`, never a bare `setTimeout` or an un-awaited promise: the function is frozen once it responds (see `POST /api/transfers`). A stream must end itself inside `maxDuration` (see `api/stocks/trades`). Module-level state is per instance: fine for coalescing and best-effort caches, never for anything a write must invalidate. One instance serves several requests, so an uncaught exception takes the others down with it.

**shadcn/ui** — Add components via `npx shadcn@latest add <name>` from `frontend/`. Do not manually edit `src/components/ui/`.
