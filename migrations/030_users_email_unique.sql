-- 030_users_email_unique.sql
-- Records the UNIQUE constraint on users.email.
--
-- The live databases already have it, but no migration ever created it, so a
-- database built from these files would accept two users with the same email.
-- POST /api/onboarding relies on it by name: a violation of users_email_key is
-- answered with 409 email_taken.
--
-- Does nothing where the constraint already exists. Not DROP and re-add, as in 028:
-- that would rebuild the index and leave a moment without the rule.

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'users_email_key' AND conrelid = 'users'::regclass
  ) THEN
    ALTER TABLE users ADD CONSTRAINT users_email_key UNIQUE (email);
  END IF;
END $$;
