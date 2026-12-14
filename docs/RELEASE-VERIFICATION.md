# Release verification · 13 December 2026

The [v2 acceptance matrix](V2-ACCEPTANCE.md) maps the handout's AT identifiers to assertions and remaining checks. The [feature register](FEATURE-TRACEABILITY.md) gives implementation status per feature. The original application's [34 numbered cases](ACCEPTANCE-TESTS.md) use a separate numbering system.

## Verified security release

The packaged application passed 96 Java tests with zero failures, errors or skips. The full local workflow ran with the restricted database login and passed all 34 numbered acceptance cases, the additional HTTP and Chromium checks, the PDF and large report tests, and the executable restore check. The same JAR refused a production startup without an MFA key and required real authenticator challenges for the Admin and Super Admin over local TLS.

MVC access contract: 318 routes, 203 POST CSRF checks, 284 sign-in checks, 214 tenant boundaries, 42 platform administrator boundaries. Each registered method is compared to the [route inventory](ROUTES.md). The [feature register](FEATURE-TRACEABILITY.md) records which individual requirements have full evidence.

Run `python src/test/acceptance/run.py --release` with `PG_BIN` set and `CHECK_RUNTIME_GRANTS=true`, `RUN_LARGE_REPORT_TEST=true`, `RUN_PDF_TESTS=true`. The archive contains the executable and source copied at the start of the same verification run.

## Previous release through V72

The final combined run exited 0 on PostgreSQL 18.4 with all optional checks enabled. Maven completed in 1 min 41 s. **All 75 JUnit tests passed**, with zero failures, errors or skips. Flyway installed all 56 migration scripts through V72. Upgrade fixtures exercised both a populated V1 database and an intermediate V72 development database missing later-added migration files.

**All 34 original acceptance cases passed**, along with the additional v2 HTTP, Chromium, financial and guest workflows. These include currency-denomination cash counts and custody, independently reviewed multi-line digital gifts, permission-scoped recording and exports, guest archive/restore previews, walk-in return to recording, VIP tables, safe receipt reprints, and authorized access after database restoration. The fixture application and database stopped cleanly. Full local output is in `target/handout-final-release.log`. The separate restricted platform suite passed 26 JUnit tests and 126 bilingual route/role checks.

| Final local measurement | Result |
|---|---|
| 30 simultaneous first cash gift commits | Median 369 ms, p95 503 ms |
| First commit and same-key retry combined | Median 475 ms, p95 515 ms |
| 40 distinct name searches across 10,000 guests | Median 4 ms, p95 4 ms |
| Full original-currency report | 20,000 of 20,000 gifts, USD 25,000 reconciled, 9.587 s |
| Four cashiers recording over HTTP | 500 gifts across four reconciled shifts, USD 500, 2.1 s posting time |
| Isolated recovery exercise | Snapshot age 0.41 s at the simulated incident. The later committed marker was excluded. Restore and verification took 8.16 s, including comparison of counts, ledger totals and private attachment bytes, an owner download and a rejected reception download. |

The service timings exclude the user's network. The earlier combined and standalone measurements below show variability on this host. Venue hardware, network and production recovery objectives need separate measurements.

## Expanded release with V58 and V64

The combined run on 13 December exited 0. Offline Maven verification took 2 min 30 s. All 66 JUnit tests passed with zero failures, errors or skips. Flyway installed 54 migrations through V72, including the new budget periods, expense custody and inventory changes. The restricted executable passed all 34 original acceptance cases and its additional v2 workflows. The command and flags were identical to the rehearsal below. The full local log is `target/handout-v58-v64-release.log`.

| Measurement | Expanded run |
|---|---|
| 10,000 guests and 40 distinct name lookups | Median 5 ms, p95 6 ms |
| 30 concurrent cashiers, first gift commit | Median 1,453 ms, p95 1,698 ms. The p95 exceeded the 1 s handout target in this run while other local verification jobs were running. |
| Initial commit and retry combined | Median 1,659 ms, p95 1,742 ms. Exactly 30 receipts and 30 balanced shifts |
| 20,000-gift report | 9.829 s for the complete report, USD 25,000 reconciled |
| Four-cashier HTTP rehearsal | 500 gifts totaling USD 500 posted in 2.2 s |
| Restore and access check | 7.89 s. Every table count, ledger total and private image digest matched. The restored executable served the authorized owner and denied reception. |

The standalone repeat, `python -u src/test/acceptance/run.py --java-only --tests ConcurrentVenueTest`, also reconciled all 30 shifts. First commits took 334 ms median and 457 ms p95. Including the same-key retry, the median was 406 ms and p95 was 475 ms. Both the standalone result and the above-target combined-run result are retained. The standalone log is `target/handout-v58-v64-cashier-benchmark.log`.

The separate signed-callback fixture passed on PostgreSQL 18.4 in 0.611 s. A valid event and its replay produced one USD 7 posting. Invalid signatures and inconsistent settlement data produced no posting. The implemented fixture uses a synthetic protocol. Live provider certification remains open.

## Earlier local release rehearsal

The runner takes a source snapshot, starts PostgreSQL on a fresh loopback port, builds an executable Spring Boot JAR, and tests synthetic accounts and events. Flyway and the runtime process use separate database logins. The Java tests use the migration owner's schema. The HTTP application runs with the restricted grants in [runtime-grants.sql](../db/runtime-grants.sql).

```powershell
$env:PG_BIN = 'C:\Program Files\PostgreSQL\18\bin'
$env:CHECK_RUNTIME_GRANTS = 'true'
$env:RUN_LARGE_REPORT_TEST = 'true'
$env:RUN_PDF_TESTS = 'true'
python -u src/test/acceptance/run.py
```

Runtime on this host comprised PostgreSQL 18.4, Maven 3.9.16, JDK 26.0.1 compiling for Java 21, and desktop Chrome in headless mode. Reproduction requires the Python dependencies listed in the [acceptance instructions](ACCEPTANCE-TESTS.md) and the project dependencies available to offline Maven.

Maven completed offline `clean verify` in 2 minutes 20 seconds. All 62 JUnit tests passed with zero failures, errors or skips. Fresh initialization applied 52 migrations through V72. A separate populated V1 fixture retained guest, gift and ledger identities, balances, a versioned receipt and its legacy closing report after upgrade.

| Local service measurement | Observed |
|---|---|
| Guest lookup across 10,000 seeded guests, 40 distinct names | Median 4 ms, p95 6 ms |
| First cash gift commit, 30 simultaneous cashiers | Median 430 ms, p95 586 ms |
| First commit plus an immediate retry with the same key | Median 561 ms, p95 609 ms. Exactly 30 receipts and 30 balanced shifts |
| Full financial report with 10,000 guests and 20,000 gifts | 10.248 s to read all 20,000 gifts, with USD 25,000 confirmed |

Lookup and commit measurements exclude browser rendering and the user's network. The full-report timer starts after seeding and covers the report service read.

The all-flags command exited 0. All 34 original HTTP, Chromium and recovery acceptance cases passed, together with the additional v2 workflows. The local run output is in `target/handout-release-restore.log`. The runner stopped the fixture application and PostgreSQL cluster.

| Workflow | Observed result |
|---|---|
| Guests and invitations | Restricted guest exports, scoped imports, seating, check-in, invitation issuance and revocation, RSVP with CSRF, and explicit Telegram consent passed over HTTP. |
| Planning and workspaces | Workspace and dashboard boundaries, local ceremony defaults, private family history, budget and vendor approvals, expense payments and returns, task dependencies, image access, schedules and calendar fixtures passed. |
| Gifts and cash | Cash, digital-payment review, items, same-key replay after loss of response, corrections, refunds, handovers, counts, and lifecycle closure preserved the tested balances. Four simultaneous cashier accounts recorded 500 additional gifts totaling USD 500 across four reconciled shifts in 4.1 s. |
| Browser and documents | Chromium verified live controls at 375, 768 and 1440 CSS pixels, saved a Khmer guest name, and printed the receipt twice. Both PDFs included the guest and confirmed amount and excluded staff history. Native report XLSX/PDF and original-currency CSV filters passed. |
| Backup and recovery | `pg_dump` used a consistent source snapshot. `pg_restore` restored a second database with every public table count, each event/currency ledger total, and stored image digests matching. Through a separate executable connected to the restored database, an owner retrieved the expected image bytes while reception received 403. Restore plus verification took 6.61 s on this fixture. |

## Recovery and installation checks

The encrypted rehearsal invoked `ops/backup-postgres.sh` using a disposable GPG key. The SHA-256 of the encrypted file matched the backup manifest and the administrator health receipt. Decryption and restore into a separate database reproduced the synthetic currency totals and image digests. The small fixture took 0.41 seconds to restore and compare. Local evidence is in `target/encrypted-backup-with-status.log`.

## Packaged demo and role checks

The clean JAR started with all 56 migrations in a separate local cluster on port 8091. All ten synthetic accounts signed in. The two administrative accounts received administrative navigation, the other eight received their workspace dashboard, and reception was denied ledger access. The cashier received the walk-in, save-and-next and repeatable payment controls. The event owner opened all 15 operational reports. Local evidence is in `target/served-final-roles.txt`. The source distribution includes its executable digest in `SHA256SUMS`.

## Platform rehearsal

Following the custody and platform changes, `CHECK_RUNTIME_GRANTS=true` with `python -u src/test/acceptance/platform.py` completed in 70.38 s on PostgreSQL 18.4. All 26 selected JUnit tests passed with zero failures, errors or skips. The running application passed 126 English/Khmer route and role checks plus restricted-login shift funding, denomination close, recipient acknowledgment, archived-owner retention, invitation revocation, and invoice history/downloads. A separate unrestricted local run passed in 64.57 s. These figures include platform tests also exercised by the main suite.

With the same PostgreSQL binary directory, `python -u src/test/acceptance/platform.py` completed a separate disposable run in 56.91 seconds. All 20 selected JUnit tests passed with zero failures, errors or skips. The executable JAR passed 126 English/Khmer route and role checks. Platform and main-suite JUnit counts can overlap.

The platform workflow exercised support intake and triage, registration policy, profile settings, account recovery, administrator MFA, delegated export rights and revocation, readiness follow-up, audit XLSX, draft plans, billing approval, scheduled plan changes and withdrawals, scheduled maintenance, administrator backup receipts, and invoice PDF. Manual payment confirmation used synthetic records. [Platform coverage](PLATFORM-COVERAGE.md)

## Deployment and venue

The HTTP rehearsal uses the demo profile and local synthetic accounts. The restored-app check starts a separate application process. The PostgreSQL 17 production-profile/TLS Compose runner previously passed 34 original cases on 12 December against the earlier build. On 13 December Docker Desktop did not return a server version, including on a bounded ten-second recheck. Startup and cleanup could not be verified for disposable Compose project `chamnongdai-uat-9a98546586e6`. The current PostgreSQL 17 production-profile run remains open. [Production and venue checks](PRODUCTION-CHECKS.md)

The local runs send no external invitation messages and initiate no external money transfers. Live SMTP, bank/payment callbacks, KHQR settlement, notification delivery and production credential handling require operator configuration and provider evidence. Telegram coverage inspects the consented composer handoff without contacting Telegram. Physical receipt printing, scanning on venue hardware, real network failover and Khmer-speaking operator sign-off remain venue activities. [Deployment](DEPLOYMENT.md) · [Guest operations](GUEST-COVERAGE.md)
