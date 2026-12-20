# PostgreSQL authentication and Flyway startup

The local endpoint is `localhost:5433/chamnongdai`, with login `chamnongdai`.
`application.properties` imports the optional `.env` in the process working
directory as Java properties. Use unquoted `KEY=value` entries without `export`;
Java properties escape rules apply (for example, a literal backslash needs `\\`).
Prefer the session environment for passwords containing special characters.
Operating-system environment variables override imported values.
The `.env` file and `.env.*` variants are ignored; `.env.example` is a template.

## Administrator steps

In pgAdmin, connect to the PostgreSQL server on **port 5433** as `postgres`.
Open Query Tool on the existing **chamnongdai database**. First inspect:

```sql
SELECT current_database(), current_user, inet_server_port();
SELECT rolname, rolcanlogin, rolvaliduntil
FROM pg_roles WHERE rolname = 'chamnongdai';
SELECT datname, pg_get_userbyid(datdba) AS owner
FROM pg_database WHERE datname = 'chamnongdai';
```

Create the role only if missing, ensure login, and grant the needed database
and schema access. This does not change existing object ownership:

```sql
DO $role$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'chamnongdai') THEN
        CREATE ROLE chamnongdai LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE;
    END IF;
END
$role$;
ALTER ROLE chamnongdai LOGIN;
GRANT CONNECT ON DATABASE chamnongdai TO chamnongdai;
GRANT USAGE, CREATE ON SCHEMA public TO chamnongdai;
```

Set your own password using pgAdmin's Login/Group Roles > chamnongdai >
Properties > Definition > Password, then Save. This avoids typing the password
into Query Tool history. The SQL equivalent, if you choose to use Query Tool,
is below: replace the placeholder privately, double any single quote in the
password, and do not save or commit the filled-in SQL.

```sql
ALTER ROLE chamnongdai PASSWORD '<YOUR_PRIVATE_PASSWORD>';
```

If `rolvaliduntil` shows an expired account, have the administrator set an
appropriate future expiry according to the installation's policy.
Do not grant broad table access or change owners speculatively. If a later
migration reports an ownership error on an existing object, inspect that
specific object and use the installation's migration owner.

## PowerShell authentication test

For a single command that prompts securely, tests authentication, and starts
Spring Boot using the same password, run from the project root:

```powershell
.\ops\start-local.ps1
```

This launcher temporarily selects the local datasource on port 5433, the
default profile, and Flyway startup migrations. It overrides stale datasource
and Flyway credential environment variables for this run, and restores the
previous environment when it exits. It does not save your entered password
to `.env`; direct `mvn spring-boot:run` still requires a correct `.env` password
or password environment variable. If script execution is restricted, use
`powershell -NoProfile -ExecutionPolicy Bypass -File .\ops\start-local.ps1`
for this script invocation.

Run from the project root. Enter the same password set for the role on port
5433; do not send it in chat. The hidden prompt keeps it out of shell history.

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5433/chamnongdai'
$env:DB_USER = 'chamnongdai'
$privatePassword = Read-Host 'PostgreSQL password for chamnongdai' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $privatePassword).Password
$privatePassword.Dispose()

# psql is installed here even though it is not on PATH in this workspace.
$psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
# If installed elsewhere, use its full path or: $psql = 'psql'
$previousPgPassword = $env:PGPASSWORD
try {
    $env:PGPASSWORD = $env:DB_PASSWORD
    & $psql -X -w -h localhost -p 5433 -U chamnongdai -d chamnongdai `
        -v ON_ERROR_STOP=1 -c 'SELECT current_database(), current_user, inet_server_port();'
    if ($LASTEXITCODE -ne 0) { throw 'Database authentication failed; stop before starting the application.' }
} finally {
    $env:PGPASSWORD = $previousPgPassword
}
```

Expected database and user are both `chamnongdai`. For a native server,
`inet_server_port()` should be 5433; a Docker server behind host port 5433
can report its internal port 5432.

If psql is unavailable, register a **new connection** in pgAdmin with host
`localhost`, port `5433`, maintenance database `chamnongdai`, username
`chamnongdai`, and your chosen password. Open Query Tool on this connection
and run the same SELECT. An existing administrator connection does not test
the application's credentials.

## Start and verify Flyway

Check override **names**, without printing secret values:

```powershell
Get-ChildItem Env: | Where-Object {
    $_.Name -match '^(DB_|SPRING_DATASOURCE_|SPRING_FLYWAY_|SPRING_CONFIG_|SPRING_PROFILES_|SPRING_APPLICATION_JSON|JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|MAVEN_OPTS)'
} | Select-Object -ExpandProperty Name
mvn spring-boot:run
```

Resolve unintended datasource/Flyway URL, user, or password overrides before
starting. Do not enable `prod` for this local migration run: the existing
production profile deliberately disables startup migrations. Do not use
`demo` as a database troubleshooting step because it seeds demo accounts.

The configured migration location is Flyway's default `classpath:db/migration`.
This checkout contains **99** versioned SQL files from V1 through V128, with
gaps; Flyway applies numeric version order, not filename lexicographic order.
Do not manufacture missing versions, enable out-of-order migration, repair
history, or baseline an existing schema merely to bypass a failure.

Require Flyway validation/migration success and the application's successful
startup message. Then run these read-only queries in pgAdmin connected to
`chamnongdai` as the application login, or through psql:

```sql
SELECT current_database(), current_user;
SELECT installed_rank, version, description, script, success
FROM public.flyway_schema_history
ORDER BY installed_rank;

SELECT count(*) AS successful_versioned_migrations,
       max(version::integer) AS latest_version
FROM public.flyway_schema_history
WHERE success AND type = 'SQL' AND version IS NOT NULL;

SELECT installed_rank, version, script
FROM public.flyway_schema_history WHERE NOT success;

SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
ORDER BY table_name;

-- Core V1 tables and both V128 tables must exist.
SELECT name, to_regclass('public.' || name) AS actual_table
FROM (VALUES ('app_user'), ('wedding'), ('guest'), ('gift'), ('payment'),
             ('ledger_entry'), ('notice_subscription'),
             ('external_notice_delivery')) AS expected(name);

-- Inspect ownership only if existing objects cause a migration error.
SELECT tablename, tableowner FROM pg_tables
WHERE schemaname = 'public' ORDER BY tablename;
```

For a clean installation of these files, expect 99 successful versioned SQL
entries, latest version 128, no failed entries, and non-null table lookups.
For an existing installation compare every recorded version/script to the
checkout and inspect the Flyway validation result; counts alone do not prove
success. Stop at a migration error and inspect it before changing SQL.

After stopping the application, clear the terminal's password if finished:

```powershell
Remove-Item Env:DB_PASSWORD
```

## Verification in this workspace

The TCP endpoint on port 5433 was reachable. Authentication with the existing
ignored `.env` password failed with SQLSTATE 28P01. No administrator session
was opened, no role or database objects were changed, and no migrations were
run. Role existence/LOGIN, Flyway history, and created tables remain unverified
until the administrator and authentication steps above succeed.
