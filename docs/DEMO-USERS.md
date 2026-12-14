# Demo user seeds

The optional `demo` Spring profile creates ten local test accounts, one active
wedding named **ChamNongDai Demo Wedding**, and its Main reception station.
Passwords are BCrypt-hashed through the existing AccountService.

## Isolated local demo

With Java, Maven, Python 3 and local PostgreSQL tools installed, run these commands in the project directory.

```powershell
mvn package
python ops/run-local-demo.py
```

Open [the sign-in page](http://127.0.0.1:8090/login) and use a synthetic account below. The launcher starts a separate PostgreSQL cluster on a free loopback port, serves the app on loopback, and removes the demo data on a normal shutdown. Use Ctrl+C in the launcher terminal to stop it. For another web port, add `--port 8091`. Set PG_BIN if PostgreSQL tools need an explicit directory.

## Start with a persistent development database from PowerShell

With your local PostgreSQL database running and your existing database settings:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Open http://localhost:8090/login (unless you set a different `PORT`).
In IntelliJ, set **Active profiles** to `demo`, or add the program argument
`--spring.profiles.active=demo` when running `ChamNongDaiApplication`.

If using the supplied Docker Compose database instead, configure its credentials:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/chamnongdai"
$env:DB_USER="chamnongdai"
$env:DB_PASSWORD="<your configured PostgreSQL password>"
$env:DB_ADMIN_PASSWORD="<separate password for new Compose volumes>" # Compose only
docker compose up -d db
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Use this profile only with a development database: it includes a known-password
Super Admin. Stop the application with Ctrl+C, then start normally with
`mvn spring-boot:run` to stop running the seeder. Created accounts remain in the
database. Do not use this demo database for production.

## Login accounts

Default password for every **new** demo account: `DemoPassword123!`

| Email | Platform role | Demo wedding role |
|---|---|---|
| superadmin@example.test | SUPER_ADMIN | None |
| admin@example.test | ADMIN | None |
| client@example.test | CLIENT | None |
| owner@example.test | CLIENT | OWNER |
| manager@example.test | CLIENT | MANAGER |
| finance@example.test | CLIENT | FINANCE |
| cashier@example.test | CLIENT | CASHIER |
| reception@example.test | CLIENT | RECEPTION |
| viewer@example.test | CLIENT | VIEWER |
| family_member@example.test | CLIENT | FAMILY_MEMBER |

`VISITOR` is anonymous access and needs no account. `OWNER` comes from the
wedding's owner_id; the other wedding roles are stored in event_member.
Platform administrators do not automatically gain access to private weddings.

To choose another password before the first seed:

```powershell
$env:DEMO_PASSWORD="YourOwnDemoPassword123!"
mvn spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Passwords must have at least 12 characters and at most 72 UTF-8 bytes.
Changing `DEMO_PASSWORD` later does not reset existing passwords.

## Try each role

- **Super Admin:** open `/admin` to create Admin/Client accounts, manage eligible
  accounts, and view `/admin/audit`.
- **Admin:** open `/admin` to view the directory and enable/disable clients.
- **Client:** create a wedding; initially has no assigned demo wedding.
- **Owner:** open the demo wedding from My weddings; manage the team and lifecycle.
- **Manager:** manage guests/stations, record gifts, review operations and reports.
- **Finance:** review digital payments, corrections, handovers and variances;
  view reports and audit.
- **Cashier:** add a guest, open a shift under Cash control at Main reception,
  then record a gift. No shift or financial entries are pre-created.
- **Reception:** manage guests and attendance without access to gift amounts.
- **Viewer:** read the wedding overview and permitted guest directory fields. An owner can grant additional scoped gift-book or report permissions with a custom read role.

- **Family member:** open the assigned ceremony. Ask the event owner to grant a financial read role if the family intends to share those records.
- **Invited guest:** use the individual link issued by event staff from a guest profile to view the invitation or RSVP.

## Re-running the seed

Existing emails keep their passwords, names, and enabled status. A conflicting
platform role causes the demo transaction to fail instead of changing that role.
An existing demo wedding keeps its state and team assignments, including changes
made while testing. Repeated starts do not create another matching demo wedding.
All demo seed writes run in one transaction; concurrent demo starts are serialized.

The normal `SUPER_ADMIN_EMAIL` / `SUPER_ADMIN_PASSWORD` bootstrap runs first when
configured. It is separate from these demo accounts; if its email matches a demo
account, that account keeps the bootstrap password.

## Seed verification

Against a separate disposable PostgreSQL database, set `DB_URL`, `DB_USER`, and
`DB_PASSWORD`, then run:

```powershell
$env:RUN_DEMO_SEED_TESTS="true"
mvn test
Remove-Item Env:RUN_DEMO_SEED_TESTS
```

The seed integration tests check password authentication data, platform and event
roles, access boundaries, repeat runs, preservation of changes, and conflicting
roles. They create the demo accounts at application startup, so use an empty
test database, not a database containing accounts you want to retain.
