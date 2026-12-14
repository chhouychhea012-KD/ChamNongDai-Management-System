# Build and deployment

The [environment example](../.env.example) lists the connection and optional service settings. See the [isolated demo](DEMO-USERS.md) for a local rehearsal with synthetic accounts.

## Distributed application

The release ZIP includes the executable in `target` and the Maven sources, migrations, administration instructions and tests. After extracting it, use `python ops/run-local-demo.py` for an isolated demonstration. To regenerate the distribution after compiling dependencies locally, run `python ops/package-release.py`. Its staging build preserves the existing test reports.

## Local evaluation

Use JDK 21 or newer with a Java 21 compilation target, Maven 3.9+ and PostgreSQL. From the project directory:

```powershell
mvn --version
java --version
$env:DB_URL = 'jdbc:postgresql://localhost:5432/chamnongdai'
$env:DB_USER = 'chamnongdai'
$env:DB_PASSWORD = Read-Host 'Local database password' -MaskInput
$env:DB_ADMIN_PASSWORD = Read-Host 'Separate Compose database administrator password' -MaskInput
docker compose up -d db
mvn clean package
java -jar target/chamnongdai-1.0.0-SNAPSHOT.jar
```

Open [the local application](http://localhost:8090). For a disposable rehearsal with the seeded role accounts, start the jar with `--spring.profiles.active=demo` and use the [demo guide](DEMO-USERS.md). Keep the demo profile and its credentials confined to that fixture. On first real startup, supply the bootstrap email and a unique strong password through the environment. Remove the bootstrap password after the first Super Admin account exists. Local ignored configuration can contain installation credentials and should stay outside distributed packages.

The expanded application uses the original V1 and V2 Flyway migrations and forward migrations for the new tables and views. Take a recoverable database backup before upgrading an installation. If an intermediate development build already recorded V72 and is missing lower-numbered migrations from this release, enable `SPRING_FLYWAY_OUT_OF_ORDER=true` for the schema-owner migration run. Remove that override afterwards. The populated V1 upgrade follows ordinary numeric migration order. Run migrations as the schema owner with the application offline. Apply the included runtime grants as that owner afterwards, then switch to a distinct runtime login with `spring.profiles.active=prod`. The production profile disables startup migrations and enables secure cookies. Terminate TLS at a trusted reverse proxy and restrict direct backend ingress.

```powershell
psql -X -v ON_ERROR_STOP=1 -v runtime_role=chamnongdai_runtime -f db/runtime-grants.sql
```

Supply the migrated database connection to this command through PostgreSQL’s normal connection configuration. A deployment administrator provisions the login role first. Retain the schema-owner credentials outside the application process.

## Verification

The local acceptance runner creates a new PostgreSQL cluster, builds an isolated copy, starts the web application, exercises business and browser flows, performs a backup/restore comparison and shuts the fixture down. Install PostgreSQL tools, Java, Maven with its dependency cache, Chromium and the [Python acceptance dependencies](ACCEPTANCE-TESTS.md). The release check also uses Python packages `openpyxl` and `cryptography` and Poppler’s `pdftoppm` executable to inspect exported reports and rehearse the production sign-in over local TLS.

```powershell
$env:PG_BIN = 'C:\Program Files\PostgreSQL\18\bin'
$env:CHECK_RUNTIME_GRANTS = 'true'
$env:RUN_PDF_TESTS = 'true'
$env:RUN_LARGE_REPORT_TEST = 'true'
python -u src/test/acceptance/run.py --release
```

The unit and integration suites include a populated V1 upgrade and ledger consistency checks. Keep manually configured `RUN_DB_TESTS=true` builds pointed at a disposable database. The runner handles those variables itself. For production TLS, credential rotation, an isolated restore and monitoring checks, see [production checks](PRODUCTION-CHECKS.md). An installation should record its own restore time, acceptable recovery point and venue/printing sign-off.

## External services

Production requires `MFA_ENCRYPTION_KEY`, the base64 encoding of 32 random bytes. Provision this value in the deployment secret manager before starting the `prod` profile and keep the same key through restarts and restores. Protect a recovery copy separately from the database. The production profile enforces MFA for Admin and Super Admin even when `MFA_REQUIRE_ADMIN=false`. Each account should store its single-use recovery codes securely.

To rehearse this policy on loopback with the executable JAR, set `PG_BIN` to the PostgreSQL binary directory and run `python src/test/acceptance/production_mfa.py`. The fixture creates its own database, runtime login, TLS certificate, MFA key and accounts. The Compose production rehearsal also enrolls the privileged fixture accounts and completes the authenticator challenge.

See [platform configuration](PLATFORM-COVERAGE.md) for SMTP with verified TLS, administrator MFA encryption, manual billing authorization and privacy/terms publication. Banking uses independently verified receiving accounts and statement matching. Live bank callbacks, dynamic KHQR provider services, payment-provider settlement and external alert delivery require the operator’s authorized integrations.

The web app serves Bootstrap, Public Sans and Battambang locally. The Chromium PDF renderer embeds the bundled Khmer font. Report PDFs require an installed Chromium executable. Full-resolution private image evidence is stored inside PostgreSQL after validating pixels, re-encoding supported formats and enforcing record-level access. Restore these tables with the rest of the database.

## Scheduling an encrypted backup

On a Linux backup host, set PGHOST, PGPORT, PGUSER and PGDATABASE, configure a protected PostgreSQL password file and import the verified GnuPG public encryption key. Set BACKUP_RECIPIENT to the full key fingerprint and BACKUP_DIR to a private mounted destination. Run `bash ops/backup-postgres.sh` from the project root. The pipeline streams a custom-format dump directly into encryption and publishes the completed archive with a SHA-256 checksum. Each run has a unique file name.

Register the script with the installation's scheduler at its chosen interval and send a nonzero exit status to its on-call monitoring. Apply the operator-approved retention policy in the backup store. Keep decryption keys in separate custody. Run a periodic drill on an isolated database with the matching PostgreSQL tools. Verify the checksum, decrypt and pipe into pg_restore with --exit-on-error. Compare table counts, private image hashes and signed ledger sums per event and currency. The acceptance runner exercises database restoration, and the installation must verify its own encrypted storage, keys, schedule, alerts and achievable recovery objective.


The encrypted backup drill exercises the same Bash script using a disposable GnuPG key and a new PostgreSQL database. Run `python -u src/test/acceptance/encrypted_backup.py` with PG_BIN configured. On Windows, set BASH_BIN to the Git Bash executable. It verifies the stored SHA-256 checksum, decrypts through a pipe and compares restored original-currency amounts and binary object hashes. The December 13, 2026 fixture passed with a 0.41-second restore-and-compare interval for two synthetic postings. This timing covers the small encryption fixture only.

Set APP_BACKUP_STATUS_PATH on the backup host to publish an atomic success marker after the archive and checksum are written. Mount the marker directory read-only for the application and set APP_BACKUP_STATUS_PATH there to its mounted path. Use an operator-owned setgid directory with a group that may read backup metadata. The marker contains the completion time in UTC and the encrypted archive checksum.

The admin health page treats a receipt older than APP_BACKUP_MAX_AGE_HOURS as stale. The default is 24 hours. It rejects oversized or malformed receipt files.
## Scheduled backup on Linux

The supplied [systemd service](../ops/systemd/chamnongdai-backup.service) runs the encrypted dump under a dedicated OS account. Its [timer](../ops/systemd/chamnongdai-backup.timer) schedules one backup daily at 02:00 UTC and catches up after downtime. The operator should select a frequency and destination consistent with the site's recovery objective.

Place the application under `/opt/chamnongdai` or change the service path. Provision the backup account, PostgreSQL read permissions, its private password file and GPG keyring. Set `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSFILE`, `BACKUP_DIR`, `BACKUP_RECIPIENT` and `APP_BACKUP_STATUS_PATH` in `/etc/chamnongdai/backup.env`. Limit that file to the administrator. Give the service account write access only to its private destination and status directory. Grant the application read access to the status file.

On the approved host, install the two units in the systemd unit directory, reload systemd, start the service once and verify its encrypted archive and checksum. Enable the timer after the operator confirms the restore and destination. Inspect its next run with `systemctl list-timers chamnongdai-backup.timer`. Record the actual scheduled run, deployed off-site lifecycle rule, restore result and alert receipt in the venue checklist.
