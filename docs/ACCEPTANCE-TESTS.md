# Acceptance tests — release gate
Run `mvn clean test` and optional database integration tests first. Manual UAT below must be performed on a disposable local database. Do not use real guest data for testing.

| ID | Action | Expected |
|---|---|---|
| 01 | Register valid user; duplicate email; short password | First succeeds, invalid requests rejected |
| 02 | Log in/out; visit protected page anonymously | Session login works; protected route redirects; logout requires POST |
| 03 | Client requests /admin | Denied |
| 04 | Admin tries to create admin or disable Super Admin | Denied |
| 05 | Disabled account tries to use existing session | Protected data/action denied |
| 06 | Client A accesses Client B event URLs, including POST | Denied; no changes |
| 07 | Receptionist opens gift book or reports directly | Denied |
| 08 | Create wedding and activate | Draft then active; station exists |
| 09 | Register guest, same name again | Warning; explicit override allows legitimate duplicate |
| 10 | Paste TSV with one malformed row | Entire batch rolls back |
| 11 | Record attendance without gift | Attendance saved, no payment |
| 12 | Cash gift without shift | Rejected |
| 13 | Open shift, record $50 and 100000 KHR | Ledger +50 USD/+100000 KHR; expected cash increases |
| 14 | Submit identical UUID twice | One gift and one posting per payment |
| 15 | Two simultaneous submissions with same bank reference | At most one accepted; rollback failed request |
| 16 | Enter KHR fractional, negative or excess amount | Rejected |
| 17 | Digital payment pending | Excluded from confirmed totals |
| 18 | Verify digital payment twice | Only first posts; second rejected |
| 19 | Change rate | Existing payment rates unchanged |
| 20 | Request correction -$10; approve as same user | Denied; separate reviewer posts delta once |
| 21 | Request refund exceeding net | Rejected |
| 22 | Handover $20 | Only approved handover reduces expected cash; gift income unaffected |
| 23 | Close shift with pending handover | Blocked |
| 24 | Count with shortage, reason | REVIEW; different reviewer can close |
| 25 | Try gift after reconciliation starts | Rejected |
| 26 | Complete with unresolved payment or shift | Blocked |
| 27 | Complete and archive after resolution | Success; subsequent edits rejected |
| 28 | CSV names beginning with formula character | Neutralized text; amounts match ledger |
| 29 | Print receipt twice | No new gift/ledger rows |
| 30 | Attempt UPDATE/DELETE on ledger via SQL | Trigger rejects |
| 31 | Remove CSRF token from form submission | 403 |
| 32 | Browser widths 375/768/1440; Khmer name input | No clipped core controls; readable text |
| 33 | Disconnect after gift POST, replay same request | One gift only; verify gift book before manual retry |
| 34 | PostgreSQL backup and restore into separate database | Counts and ledger totals match |

Additional production gates: test concurrent shift creation and close vs gift posting, review privileges, configure HTTPS and secure cookies, run dependency/security scans, verify CDN assets or vendor locally, load test with realistic wedding sizes and document recovery procedures.

## Repeating the acceptance run

The executable checklist creates a temporary PostgreSQL cluster and a second database for the restore check. It runs a clean Maven build in a temporary copy, starts the packaged application on loopback, and drives its HTML forms and Chromium print output with synthetic accounts and guests. It also runs a 500-guest rehearsal with four cashiers.

Requirements are a JDK, Maven with the project dependencies and clean/verify plugins cached, PostgreSQL client and server tools, Chrome, and Python with `requests`, `beautifulsoup4`, `psycopg2` (or `psycopg2-binary`), `websockets` with the synchronous client and `pypdf`. On Windows, run from the project directory:

```powershell
$env:PG_BIN = "C:\Program Files\PostgreSQL\18\bin"
# Set CHROME_BIN if Chrome is installed outside its standard location.
python -X utf8 -u src/test/acceptance/run.py
```

The final exit code covers the clean build, all 34 cases, the extra concurrency checks, the rehearsal, and temporary service cleanup. A failed assertion reports the operation that needs investigation.

## Performing a restore drill

The PostgreSQL 17 Docker Compose run also exercises this drill with the database container's own utilities. See [the production and venue checks](PRODUCTION-CHECKS.md).

1. With the PostgreSQL connection environment set for the source, create a custom-format backup using `pg_dump -Fc -f wedding.dump SOURCE_DATABASE`. Secure the backup as guest financial data.
2. Create a separate empty database owned by the application database owner. Restore using `pg_restore --exit-on-error -d RESTORED_DATABASE wedding.dump`. Provision referenced database roles first when restoring to another cluster.
3. Compare all application table counts and `SELECT event_id, currency, sum(amount) FROM ledger_entry GROUP BY event_id, currency ORDER BY event_id, currency` in source and restored data. Use a quiescent source or a consistent reference snapshot for this comparison.
4. Before a production cutover, validate the restored wedding, receipts and reports with the designated operator. The acceptance runner exercises backup and restoration on an isolated local fixture.

The A4 report geometry check uses the Python package `pdfplumber`.
