# ChamNongDai — ចំណងដៃ

The distribution includes the executable in `target` and its digest in `SHA256SUMS`. For a local walkthrough with synthetic accounts, run `python ops/run-local-demo.py` after extracting the ZIP. From a source-only checkout, run `mvn package` first. Open [the local website](http://127.0.0.1:8090/) or [the admin dashboard](http://127.0.0.1:8090/admin). The [demo guide](docs/DEMO-USERS.md) lists the account for each role. The [release verification](docs/RELEASE-VERIFICATION.md) records what passed and the remaining work.

## Java Spring MVC digital gift and ceremony management
A server-rendered Cambodian wedding gift management application. No REST API, SPA, Node.js build or separate frontend server is required.

The [website template inventory](docs/TEMPLATE-COVERAGE.md) maps each page and shared fragment to its renderer and checks its form and link destinations.

The [UI redesign plan](docs/UI-REDESIGN.md) describes the shared burgundy and ivory interface, workflow navigation and earlier dashboard pilot. See the [source architecture and complete table inventory](docs/UI-ARCHITECTURE.md) and [current UI verification](docs/UI-VERIFICATION.md) for implementation details and testing limits.

Start with the [full product implementation status](docs/IMPLEMENTATION-STATUS.md) for the 48 modules and [feature register](docs/FEATURE-TRACEABILITY.md) for the 335 numbered requirements. The [217-feature acceptance report](docs/ACCEPTANCE-FOLLOWUP.md) identifies open software work, and the [provider and venue checklist](docs/acceptance/PROVIDER-AND-VENUE.md) lists the responsible parties and evidence needed on site. The [release verification](docs/RELEASE-VERIFICATION.md) distinguishes the original 34 acceptance cases from the expanded PostgreSQL, browser and financial tests. [Deployment instructions](docs/DEPLOYMENT.md) cover first startup, upgrades, role grants and backup.

## 1. Prerequisites
- JDK 25 or newer with a Java 25 compilation target.
- Maven 3.9+ installed and available on PATH, internet access for Maven dependencies.
- PostgreSQL 17 or 18. The Compose file pins PostgreSQL 17. The release acceptance run used PostgreSQL 18.4.
- Bootstrap 5.3.3 is bundled. Install Chromium on the application host for native PDF generation.

## 2. Spring Initializr settings
Project Maven; language Java; Spring Boot 4.2.0; group `com.assignment`; artifact `chamnongdai`; package `com.assignment.chamnongdai`; JAR; Properties; Java 21. Select Spring Web MVC, Thymeleaf, Spring Security, JDBC API, Validation, PostgreSQL Driver and Flyway Migration. This archive already contains the Maven project; you do not need to regenerate it.

## 3. Start PostgreSQL
Option A: set `DB_PASSWORD` for the application and `DB_ADMIN_PASSWORD` to a separate cluster administrator password, then from the extracted project folder run `docker compose up -d db` and `docker compose ps`.
The initialization SQL runs once on a new volume and gives the application a non-superuser database owner. Existing volumes retain their roles and passwords. For an older Compose volume, have its administrator provision a separate administrative login, rotate any reused password, and remove cluster-level privileges from the application login after confirming administrative access.

Option B: using pgAdmin, create a login role `chamnongdai` with your own password, create a database named `chamnongdai` owned by that role, then configure the following variables. Flyway automatically creates the tables. Do not run the migration twice manually.

## 4. Windows PowerShell setup
For authentication failures, follow [PostgreSQL startup troubleshooting](docs/POSTGRESQL-STARTUP.md) for port 5433, pgAdmin role setup, hidden password entry, and Flyway verification.

```powershell
java -version
mvn -version
$env:DB_URL="jdbc:postgresql://localhost:5433/chamnongdai"
$env:DB_USER="chamnongdai"
$env:DB_PASSWORD="<your configured PostgreSQL password>"
$env:DB_ADMIN_PASSWORD="<separate password for new Compose volumes>" # Compose only
$env:SUPER_ADMIN_EMAIL="owner@example.test"
$env:SUPER_ADMIN_PASSWORD="ReplaceWithYourOwnLongPassword!"
mvn clean test
mvn spring-boot:run
```
On Linux/macOS, use `export DB_URL=...` etc. Alternatively configure the variables in IntelliJ Run Configuration, import `pom.xml` as a Maven project, choose SDK 21, then run `ChamNongDaiApplication`.
Open http://localhost:8090 (or your configured `PORT`). Bootstrap credentials are used only if no Super Admin exists; unset the password after successful initialization. Normal startup has no default Super Admin password. For optional local test accounts covering every role, run `mvn spring-boot:run "-Dspring-boot.run.profiles=demo"` and see [Demo user seeds](docs/DEMO-USERS.md) for credentials and wedding assignments. Otherwise, register ordinary client accounts to test cashier and finance roles.

## 5. First wedding: complete walkthrough
1. Register and sign in as a CLIENT. Open My weddings → New wedding, specify bride, groom, date, venue and an accounting rate (4000 is an example, not a live rate).
2. Guests → create a guest group, add guests or paste tab-separated Excel rows. E.g. `Sok Dara<TAB>012345678<TAB>GROOM<TAB>2`. No header. Duplicates require explicit override when manually entering.
3. Team → assign a registered cashier and a finance reviewer by email. Main reception station is created automatically; add others if required.
4. Overview → record the backup and verification procedure review → Preparing → Ready → Active. Cashier logs in using their own account, opens a shift, enters opening USD and KHR. Guest attendance is independent.
5. Record gift → select guest, enter cash 50 USD and 100000 KHR, or digital payments against an independently verified receiving account with distinct references. Save. Gift book displays net confirmed amounts only. Print acknowledgment if desired.
6. Capture the actual statement entry on the Bank page. An independent finance reviewer compares account, reference, currency and amount in Approvals, then approves or rejects. Never verify a screenshot alone.
7. If a gift was incorrectly recorded, open its details and submit a correction. A different authorized reviewer approves the signed delta. Actual refunds are separate; cash refunds need an open requester shift, and cash corrections require the original shift to remain open.
8. Cash control → request handover to a named central custodian; independent reviewer approves only after custody is confirmed. The gift total remains unchanged.
9. Owner → Start reconciliation. Cashier counts each currency, submits actual balances and a reason for any variance. Reviewer approves variance. Resolve pending transfers and adjustments before closing.
10. Finance or Manager → Reports → approve the current final report. Owner → Complete and Archive. Private reports support CSV, XLSX and PDF. Completed/archived events are read-only.
11. Sign in as bootstrap Super Admin → Administration. Create Admin accounts and enable/disable eligible users; platform access alone does not grant wedding finances.

## 6. Build and tests
`mvn clean test` runs unit tests. To run integration tests against a **separate disposable database**, configure DB_URL/DB_USER/DB_PASSWORD for it, then set `RUN_DB_TESTS=true` and run `mvn test`. Tests insert unique records and do not clean immutable ledgers. Do not point integration tests at production.
`mvn clean package` creates `target/chamnongdai-1.0.0-SNAPSHOT.jar`; run with `java -jar target/chamnongdai-1.0.0-SNAPSHOT.jar` using the same database configuration.

## 7. Project documentation
- [Supplied v2 product handout](docs/PRODUCT-SPEC-v2.md) and [earlier MVP handout](docs/MVP-HANDOUT.md).
- `docs/ACCEPTANCE-TESTS.md`: release gate and manual checks.
- [Production and venue checks](docs/PRODUCTION-CHECKS.md) covers the PostgreSQL 17 Compose rehearsal, the restricted database login, TLS, recovery and on-site sign-off.
- `docs/STATUS.md`: what is implemented, simplified or deferred; build limitations.
- `src/main/resources/db/migration/V1__schema.sql`: PostgreSQL DDL.

Production: configure TLS, secure cookies (`COOKIE_SECURE=true`), rotate credentials, use a least-privileged runtime database role, restrict access to exports, add rate limiting and monitoring, test backups and restore, and complete browser and concurrency testing. Compose requires an explicit development database password.
