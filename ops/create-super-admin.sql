-- One-off: create ONE new SUPER_ADMIN account in app_user (table from Flyway V1, columns from V20/V23).
-- Run by hand with psql; this file lives outside db/migration, so Flyway never runs it.
--
-- Required psql variable: hash  (the BCrypt hash produced by ops/BcryptHash.java, cost 12)
--   psql -h localhost -p 5433 -U <db_user> -d chamnongdai -v ON_ERROR_STOP=1 -v hash="$hash" -f ops/create-super-admin.sql
--
-- Sign-in uses the email address (the application has no username column).
-- Nothing is updated or deleted; existing accounts are never changed.

\set ON_ERROR_STOP on
\set VERBOSITY terse

-- 1. The hash variable must be present.
\if :{?hash}
\else
  \echo 'ABORTED: pass the BCrypt hash with  -v hash="..."'
  \quit
\endif

BEGIN;

-- 2. The hash must look like a BCrypt cost-12 hash (:'hash' is quoted safely by psql).
SELECT (:'hash' ~ '^\$2[aby]\$12\$[./A-Za-z0-9]{53}$') AS hash_ok \gset
\if :hash_ok
\else
  ROLLBACK;
  DO $$ BEGIN RAISE EXCEPTION 'ABORTED: the value is not a BCrypt cost-12 hash. Nothing was written.'; END $$;
\endif

-- 3. Refuse to continue if this email or display name is already used (any letter case).
SELECT EXISTS (SELECT 1 FROM app_user WHERE lower(email) = 'superadmin@gmail.com') AS email_taken \gset
\if :email_taken
  ROLLBACK;
  DO $$ BEGIN RAISE EXCEPTION 'ABORTED: superadmin@gmail.com already exists. Nothing was written.'; END $$;
\endif

SELECT EXISTS (SELECT 1 FROM app_user WHERE lower(display_name) = 'superadmin') AS name_taken \gset
\if :name_taken
  ROLLBACK;
  DO $$ BEGIN RAISE EXCEPTION 'ABORTED: an account with the display name superadmin already exists. Nothing was written.'; END $$;
\endif

-- 4. Insert exactly one new row. ON CONFLICT covers a concurrent insert of the same email
--    (app_user.email is UNIQUE). Other columns use their table defaults.
INSERT INTO app_user (display_name, email, password_hash, role, enabled, lifecycle)
VALUES ('superadmin', 'superadmin@gmail.com', :'hash', 'SUPER_ADMIN', TRUE, 'ACTIVE')
ON CONFLICT (email) DO NOTHING
RETURNING id, email, display_name, role, enabled, lifecycle;

COMMIT;

\echo 'If one row is shown above, the account was created. If no row is shown, nothing was inserted.'
