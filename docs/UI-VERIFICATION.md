# Ceremony interface verification

This change preserves Spring MVC, Thymeleaf, JdbcTemplate, the existing controllers,
financial transactions and Flyway migrations. The shared visual system is loaded by
the public/workspace layout and the authentication layout. Dedicated invitation and
print layouts remain separate.

## Changes delivered

- Burgundy, ivory and soft gold surfaces, readable controls and local Khmer typography.
- A public homepage explaining the actual guest, gift and reconciliation workflows.
- Grouped workspace/platform navigation and role-guarded event workflow menus.
- Mobile navigation with expanded state, keyboard dismissal and a fallback without JavaScript.
- Dashboard metrics before optional filters, filter reset, and separate onboarding/search-empty states.
- Larger authentication controls and a compact mobile sign-in header.
- Email sign-in labels matching the backend, with the nonfunctional device-remembrance checkbox removed.
- Keyboard access to horizontally scrollable tables, accessible focus and existing display preferences.
- Bootstrap LF line endings pinned in `.gitattributes`: Windows CRLF conversion had caused
  its existing SHA-384 integrity attribute to reject the stylesheet. The upstream digest is retained.
- A local brand favicon, preventing the browser's default missing-favicon request.

No controllers, database objects, migration files or runtime dependencies were added.
The existing form actions, CSRF handling, financial idempotency and permission expressions
remain in use. Test snapshots contain synthetic models only; they are not application data.

## Checks performed

| Check | Result |
|---|---|
| `mvn -o test` | 142 tests discovered: 29 passed, zero failures/errors, 113 skipped because their database/external prerequisites were not enabled |
| Six new Java presentation tests | Passed: actual Thymeleaf rendering, English/Khmer messages, CSRF fields, supported login controls, dashboard states, financial navigation grants and bundled Bootstrap integrity |
| Existing template-to-route contract | Passed: 112 templates, 281 forms, 599 method/path or asset references; known shell content slots resolve correctly |
| Headless Chromium | 24 rendered page/viewport combinations at 375, 768 and 1440 pixels; no document horizontal overflow, JavaScript exceptions or console errors; all linked stylesheets loaded |
| Browser interactions | Mobile menu open/close and Escape; password visibility; required-field validation; filtered dashboard disclosure; mobile navigation remains available without JavaScript |
| Existing running backend | Read-only HTTP checks passed for 15 public pages, CSRF fields, four restricted-route redirects to login and four local assets |
| Source checks | JavaScript syntax and scoped Git whitespace checks passed |

The Chromium tests load actual Thymeleaf output produced by Java tests with synthetic
page models through a local fixture server. They test rendering and browser behavior;
they do not certify database writes, authentication success or financial operations.
The separate HTTP probes exercise the already-running backend anonymously.

## Reproduce

```powershell
mvn test
node src/test/acceptance/ui_presentation.mjs
```

The browser check requires Node 22+ and installed Chrome. Set `CHROME_BIN` if Chrome
is installed elsewhere. Screenshots and machine-readable results are written to
`target/ui-review/`, including `browser-results.json` and `live-http-results.json`.

The existing Python contract check needs Beautiful Soup:

```powershell
python src/test/acceptance/template_contract.py
```

## Remaining integration checks

The saved `.env` database password was still rejected by PostgreSQL on port 5433
with SQLSTATE 28P01. A fresh database-backed startup and live schema inspection
were not verified. The inventory of 142 table declarations is from migration source.

An existing application instance was already serving on port 8090. It picked up updated
templates after Maven copied resources, but caches its message bundles. Restart it to
load new English/Khmer keys. Use the working PostgreSQL password locally:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\ops\start-local.ps1
```

After database authentication succeeds, verify signed-in Client/Admin/Super Admin and
event-role navigation, actual form submissions, financial reviews, exports and lifecycle
transitions using approved test data. Do not enable database integration suites against
the existing database: several insert records and immutable financial history. The
database and external-provider tests skipped here remain unverified for this change.
