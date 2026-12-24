-- 029_create_auth_schema.sql
-- Storage for auth-service, the Spring service that replaces Auth0.
--
-- The schema is a boundary: only auth-service reads or writes it, through its own
-- role, and that role can't see the app's tables. For the same reason users.auth_id
-- has no foreign key to auth.users.
--
-- Additive only. auth0_id stays (now nullable) so the Auth0 build keeps working
-- until the cutover is final.
--
-- The role is created without a password, so it can't log in yet. Set one by hand on
-- each branch, never in this file:
--   ALTER ROLE auth_service PASSWORD '...';

CREATE SCHEMA IF NOT EXISTS auth;

CREATE TABLE IF NOT EXISTS auth.users (
  id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  email          TEXT NOT NULL,
  password_hash  TEXT NOT NULL,
  created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_auth_users_email
  ON auth.users (lower(email));

-- Only a SHA-256 of the session token is stored, so a leaked table can't be used to
-- log in. expires_at moves forward on every refresh, up to a fixed limit after
-- created_at; auth-service sets both durations.
CREATE TABLE IF NOT EXISTS auth.sessions (
  id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  token_hash    BYTEA NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
  created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  last_used_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  expires_at    TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_auth_sessions_user_id
  ON auth.sessions (user_id);

-- Postgres has no CREATE ROLE IF NOT EXISTS.
DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'auth_service') THEN
    CREATE ROLE auth_service LOGIN;
  END IF;
END
$$;

GRANT USAGE ON SCHEMA auth TO auth_service;
GRANT SELECT, INSERT ON auth.users TO auth_service;
GRANT SELECT, INSERT, UPDATE, DELETE ON auth.sessions TO auth_service;

-- Links an app user to their auth.users row.
ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_id UUID UNIQUE;
ALTER TABLE users ALTER COLUMN auth0_id DROP NOT NULL;
