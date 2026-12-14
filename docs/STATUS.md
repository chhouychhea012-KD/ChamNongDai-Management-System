# Implementation and verification status

The [current acceptance reconciliation](ACCEPTANCE-FOLLOWUP.md) covers the 217 previously open requirements across all 48 modules. The [release verification](RELEASE-VERIFICATION.md) describes the packaged executable. Entries below record earlier release rehearsals.

## PostgreSQL 17 Compose verification on 12 December 2026

The clean build passed 10 Java tests. All 34 numbered acceptance cases passed on PostgreSQL 17.12 through Nginx and the Java 21 application running with the `prod` profile. The application used a dedicated runtime login. The fixture included synthetic accounts and an isolated database volume. A 500-guest rehearsal across four cashiers reconciled USD 125 per shift. PostgreSQL 17's backup tools restored every table count and per-wedding, per-currency ledger total into a second database.

See [production checks and venue sign-off](PRODUCTION-CHECKS.md) and the per-case output in `target/pg17-production-checks.log`.

The proxy redirected HTTP to HTTPS. The client verified the fixture certificate and hostname, HSTS, secure session-cookie attributes and a fresh authenticated session after login. The runtime login lacked schema creation and ledger mutation privileges. Stopping the application produced a failed HTTPS probe and a matching proxy access-log entry. After rotating the disposable runtime password, a new connection with the old password was rejected and authenticated service recovered with the replacement. The runner exited successfully and removed its containers and volume. Delivery of notifications to the installation's on-call operators remains a deployment check.

## Earlier PostgreSQL 18 acceptance run on 12 December 2026

| Check | Result |
|---|---|
| Clean Maven verify | 10 tests passed, zero failures, errors or skips. Java 26 ran Java 21-targeted code. |
| Numbered MVP checklist | All 34 cases passed on a fresh PostgreSQL 18.4 database using the executable JAR and synthetic data. |
| Concurrency | Competing station openings produced one winner. Account disablement overlapping with shift opening left no stranded shift. Gift posting overlapping with shift closure preserved balances. A payment approved between report queries did not split the report across snapshots. |
| Printing and layout | Chromium produced two guest receipt PDFs without internal adjustment reasons, staff review history or ledger entries. Item descriptions appeared on the receipt and printed report. Nine screens were exercised at 375, 768 and 1440 pixels. A Khmer guest name entered in the browser was saved and read back. |
| Reception rehearsal | Four concurrent cashier sessions posted 500 gifts for 500 guests. All four shifts reconciled at USD 125 each and the owner completed the wedding. Posting alone took 1.1 seconds on this local machine. |
| Recovery | A custom-format backup restored into a second database. All public table counts and each wedding's signed ledger totals by currency matched. |
| Configuration and dependencies | Compose configuration validated. Its initialization SQL ran on local PostgreSQL. The application login had no superuser, database-creation or role-creation privileges. The Bootstrap stylesheet matched the configured SHA-384 digest. An OSV query returned zero matching advisories for the 71 runtime Maven dependencies and Bootstrap 5.3.3. |

The [numbered checklist, runner instructions and restore drill](ACCEPTANCE-TESTS.md) cover the local verification. The PostgreSQL 18 run's detailed per-case output is in `target/mvp-acceptance.log`.

Existing installations still need credential rotation wherever the previously embedded password was used. New Compose volumes require separate `DB_PASSWORD` and `DB_ADMIN_PASSWORD` values. The actual installation's certificate, role grants, alert delivery and recovery procedures, together with venue and printer sign-off, need evidence from that installation.

## Implementation notes

- Source includes a Maven Spring Boot 4.2.0 project, PostgreSQL Flyway schema, Spring Security form login, server-rendered Thymeleaf templates, Bootstrap 5, custom CSS and JS, role/event checks, transaction services, docs and tests.
- Java 21 selected instead of the screenshot's Java 25 for LTS compatibility and available JDK. Java 25 is an alternative. JDBC selected instead of JPA; HTML views rather than JSON APIs per requirement.
- Simplifications: event ownership instead of separate multi-organization workspace; fixed roles rather than custom permission editor; English interface with selected Khmer labels; TSV paste rather than native XLSX; CSV and browser print instead of native XLSX/PDF; manual bank verification; single external handover destination description; no stored receipt snapshots; basic lifecycle and no reopening; no automated readiness score; no full audit diff; no formal cash custody ledger beyond shifts; no separate notifications; no automated account verification, reset or MFA; no standalone SaaS billing.
- Security caveats: no application login rate limiting; add reverse proxy controls, TLS, secrets management, independent DB owner/runtime roles, monitoring, session revocation, data retention rules and external security review. PostgreSQL triggers are not protection against database administrators. Demo defaults are local only.
- Profiles support display-name and password changes. Administrators can rename eligible accounts and control their enabled status. Wedding managers and owners can rename and remove groups and stations and remove guests. Used stations and guests with gifts retain their history. Move guests before deleting their group. An active wedding must keep a station.
- The guest directory and gift book paginate matching results. Gift details show correction and refund requests, reviewers and outcomes.
- Local verification used PostgreSQL 18, Maven and a runnable Spring Boot JAR. Form submissions covered registration, sign-in, profile updates, account management, wedding creation and edits, team assignments, guest import and attendance, directory CRUD, mixed gifts, digital verification, corrections, refunds, handovers, variance review, reconciliation, archive and CSV totals.
- Chromium checks covered dashboard, guests, team and reports at 375, 768 and 1440 pixels and the print stylesheet. Venue acceptance, capacity testing on deployment hardware and production deployment remain separate release checks. See [the acceptance checklist](ACCEPTANCE-TESTS.md).
