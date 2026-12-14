# Production and venue verification

The [provider and venue sign-off table](acceptance/PROVIDER-AND-VENUE.md) maps each live dependency to the handout, the responsible operator and the evidence to collect.

## Release controls exercised locally

- Set `APP_UPLOAD_SCANNER` to an absolute path to a locally installed scanner, such as the installation's ClamAV executable. The application passes one temporary file path, accepts exit code zero and rejects code one. An unavailable scanner, timeout or other exit code stops the upload. The file is removed after inspection. Verify signatures and a known-clean upload on the target installation.
- `APP_PRIVATE_IMAGE_COUNT` and `APP_PRIVATE_IMAGE_BYTES` can lower the per-record attachment limit and per-image byte limit. Supported maxima are ten files and 3 MiB per file. Private evidence is held in PostgreSQL and follows the database backup policy.
- `APP_DB_POOL_MAX` and `APP_DB_CONNECT_TIMEOUT_MS` bound the JDBC pool and connection wait. `APP_MIN_FREE_BYTES` sets the temporary-storage alert threshold. Route the structured `event=operations_health` alert and recovery logs to an on-call receiver. The administrator health page shows current signals. Monitor database storage and archive storage at their own hosts.
- Closed-profile redaction is disabled by default. After an operator approves the policy, set `APP_CLOSED_PROFILE_DAYS` and `APP_CLOSED_PROFILE_POLICY` to its interval and version. The Super Admin reviews and confirms one voluntarily closed, eligible client account at a time under Settings. The operation removes current profile contacts and credentials, keeps historical financial and audit references, and prevents reactivation. Review retention of business records, support cases, backups and provider-held data separately.
- To repeat the advisory check, run `mvn --offline org.apache.maven.plugins:maven-dependency-plugin:3.11.0:list -DincludeScope=runtime -DoutputFile=target/resolved-runtime-dependencies.txt` followed by `python ops/check-dependencies.py`. The second command sends public package coordinates and versions to OSV and returns a nonzero exit for advisory matches or an incomplete check.

## Repeating the isolated Compose run

From the project directory, run `python -X utf8 -u src/test/acceptance/production.py`. Use a local Docker engine with Compose, Maven and its cached build dependencies, a JDK, Chrome, and the [acceptance runner's Python packages](ACCEPTANCE-TESTS.md) plus `cryptography`.

The runner uses the repository’s `compose.yaml` and a test overlay with a fresh project name, local ports, passwords, and volume. Maven migrates the empty PostgreSQL database and builds the JAR. The running application uses Java 21, the `prod` Spring profile, an independent database login, and the schema produced by the migration. Only the synthetic fixture contains the demo accounts used by the tests. Nginx terminates TLS. The test client trusts an ephemeral local CA, and the disposable Chrome session pins the fixture certificate. The runner removes its containers, network and volume on exit.

## Deployment controls

Images used in the 12 December 2026 rehearsal:

| Image | Digest |
|---|---|
| `postgres:17` | `sha256:97fb53376be3e4fb1a8a61421daa69dcc3bf2fa39bda3259f5245f9a455af1a9` |
| `eclipse-temurin:21-jre` | `sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b` |
| `nginx:stable-alpine` | `sha256:f0727776f9401cbf050049551a438f4a5343b007220b14c9432af54a0bb9a849` |

| Control | Evidence to collect on the installation |
|---|---|
| TLS and sessions | Open the real hostname on each device without a certificate warning. Confirm HTTP redirects to HTTPS, sign-in stays on the public hostname and port, and the session cookie has Secure, HttpOnly and SameSite=Lax. Restrict access to the backend so only the trusted proxy can supply forwarding headers. |
| Database access | Run Flyway as the schema owner during deployment. Provision a separate login with no ownership, superuser privileges or owner-role membership. Apply `db/runtime-grants.sql` to the migrated database using `psql -v ON_ERROR_STOP=1 -v runtime_role=YOUR_RUNTIME_ROLE -f db/runtime-grants.sql`. Use the runtime login for the application with the `prod` profile. Review grants when adding tables or sequences. |
| Credential rotation | Use the installation's secret store and an agreed maintenance window. Verify the new credential opens a fresh connection, the app signs in after restart, and the retired credential is rejected for new connections. Review existing sessions separately. |
| Monitoring and recovery | Check application readiness through the public proxy, database connectivity from the application network, and backup freshness. During an agreed drill, confirm the primary and backup operators receive a failure notification and a recovery notification. Restore the latest operational backup into a separate database and compare counts and ledger totals. |
| Public access | Confirm the proxy exposes only the intended entry points. Check production login throttling, restrict financial exports and verify the real deployment contains only intended accounts. |

## Venue sign-off

Use a rehearsal wedding and synthetic guest details. Record the venue, date, device or station, outcome and responsible operator for each check.

| Who | Verify at the venue | Pass evidence |
|---|---|---|
| Venue network lead | Sign in from every reception desk over the actual Wi-Fi or wired connection. Switch to the backup connection and reconnect after a brief interruption. | The correct HTTPS hostname works on both connections. A retried submission appears once in the gift book. |
| Reception and cashier | Enter and search a Khmer name on the actual phone or laptop. Record a mixed USD/KHR gift and an item-only gift from separate stations. | Khmer text is legible, amounts match the entries, and the correct operators see each gift. |
| Cashier and couple | Print a real receipt and a report on the venue printer using the intended browser, paper size, and scale. Reprint once. | Khmer glyphs, item text and currency columns fit on paper. The receipt omits internal notes. Reprinting preserves the gift total. |
| Owner and finance reviewer | Compare a synthetic bank or QR reference with the chosen verification procedure. Rehearse an adjustment, a cash handover, a variance, closure and archive using separate accounts. | The physical count reconciles to each shift. The owner can explain the final confirmed totals and differences. |
| Venue lead and on-call operator | Exercise the power/network fallback and the agreed manual intake procedure. Locate backup access, the printer fallback and the incident contact. | Staff know how to continue intake, reconcile after recovery, and reach someone who receives the actual alerts. |

Private images reside in the private PostgreSQL database selected by the environment's database connection settings. `APP_PRIVATE_IMAGE_TYPES` accepts a comma-separated subset of `image/png,image/jpeg`. `APP_PRIVATE_IMAGE_COUNT` and `APP_PRIVATE_IMAGE_BYTES` can lower the per-record and per-file limits. After the operator approves a holding period and a policy version, the schema owner can invoke `purge_removed_private_image(image_uuid, holding_days, policy_version)` for an individually reviewed, removed profile or task attachment. The operation preserves published or referenced images and financial evidence. A successful removal records the database login, policy and time. The application login cannot invoke the purge. Apply the separately approved retention schedule to backup copies.
## Incident rehearsal

1. Record the observed time, event or platform scope, affected record IDs and request correlation ID. Keep private guest details, raw tokens, passwords and full payment references out of tickets and alerts.
2. Have an authorized platform or event administrator revoke the affected membership, export grant or account sessions as appropriate. Confirm a previously authenticated session loses access. Preserve original receipts and ledger entries through the investigation.
3. Review the scoped audit directory and record relevant entry IDs and outcomes. Restrict evidence to the designated reviewers. Document any earlier action whose actor or original value was never captured.
4. When recovery is needed, restore an encrypted backup into a separate restricted environment. Compare the snapshot time, row counts, private attachment hashes, and signed postings by currency. Obtain the owner's decision before changing the operational database.
5. The incident lead records the containment and recovery times, approving reviewer, remaining exposure and follow-up owner. Apply the installation's approved handling and retention rules to exported evidence and backups.

The local security recovery, audit, redaction and executable restore fixtures exercise these controls. The target installation must designate incident contacts and rehearse the entire sequence with its own access, alerts, keys and retention policy.
