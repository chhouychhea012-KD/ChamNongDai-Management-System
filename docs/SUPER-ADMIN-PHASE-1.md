# Super Admin control center — Phase 1

## Entry points and compatibility

The existing `GET /admin` route now opens the new platform overview for an enabled, active `SUPER_ADMIN` account. `GET /admin?section=overview` explicitly requests that view and performs a Super Admin check in the controller. `SuperAdminOverview.load` independently authorizes its actor before reading metrics.

The existing directory remains at `/admin?section=users`. Existing `/admin?q=...`, role/status filters, sorting, and pagination continue to select the directory. Its filter form and pagination now preserve `section=users`. A normal `ADMIN` visiting `/admin` still receives the previous `admin/index` view; requesting `section=overview` is denied. No new HTTP route, schema table, migration, or permission grant was introduced.

The shared layout loads the control-center header, sidebar, stylesheet, and script only when the authorized overview model sets `superAdminOverview=true`. Public, customer, and other existing admin screens keep their existing presentation. The older admin sidebar gains a link back to the user directory for Super Admins.

## Implemented overview

- Burgundy, champagne, ivory, and white layout with original inline SVG icons, sticky/collapsible sidebar, mobile navigation, breadcrumbs, profile menu, language switch, and account search.
- Eight linked metrics: registered accounts, workspaces, events, active subscriptions, open invoices, total support tickets, registrations over seven days, and platform activity over seven days.
- Fourteen daily account/workspace/event creation series, zero-filled by date, with a native expandable table exposing the exact chart values. Day boundaries use `Asia/Phnom_Penh`; today is marked partial.
- Current active/trial subscription distribution by plan; actual event lifecycle distribution.
- Confirmed platform payments, refunds, net receipts, and transfer counts, separately for each currency.
- Open-support, trial, and scheduled-invoice counts; five upcoming-event metadata rows; five recent accounts; six recent platform audit rows.
- Real unread notification count for the signed-in administrator. Search, profile, notifications, billing, support, settings, audit, and directory links use existing routes.
- Empty states, accessible chart labels, keyboard profile-menu dismissal, reduced-motion handling, and a refresh status announcement. Refresh performs a normal server request; no frontend statistics are synthesized.
- 87 synchronized `super.*` translation keys in English and Khmer. Khmer copy should receive a fluent-speaker review before release.

## Data and financial definitions

| UI | Source and definition |
|---|---|
| Registered users / new registrations | `app_user`; all records / `created_at >= now() - interval '7 days'` |
| Workspaces | `workspace`; all records, including archived |
| Events and lifecycle counts | `wedding`; all records, including archived/cancelled; existing `status` values |
| Active subscriptions | `workspace_subscription.status='ACTIVE'`, started, and not expired |
| Current trials | Same time bounds with `status='TRIAL'`; displayed separately |
| Subscription distribution | Current ACTIVE and TRIAL records joined to `plan_version`, grouped by plan code |
| Open / scheduled invoices | `billing_invoice.status='OPEN'` / `'SCHEDULED'`; no invented pending-payment state |
| Support | `support_ticket`; total and non-RESOLVED counts |
| Platform activity | `audit_log` with `event_id IS NULL`; no event audit contents |
| Payment summary | `billing_payment` less the sum of `billing_refund.amount` per payment, grouped by payment currency; same calculation as `BillingService.adminPage` |
| Upcoming events | `wedding` joined to owner `app_user.display_name` and `workspace.name`; date/status/name metadata only; excludes completed, archived, and cancelled events |
| Recent accounts | Explicit `id,display_name,role,lifecycle,created_at` projection; no contact data or authentication secrets |
| Notifications | Existing `NotificationService.unreadCount(actor)`; recipient-scoped |

Counts and lists are loaded in a read-only repeatable-read transaction for a consistent snapshot. There are no invented growth percentages, forecasts, combined-currency totals, or event-finance sums. Payment records are confirmed transfers, not open invoice totals or recognized revenue.

## Privacy and authorization

The overview does not select gifts, payments belonging to wedding events, ledgers, evidence, memory metadata, media bytes, password hashes, tokens, MFA secrets, audit raw detail, or audit before/after state. Event rows have no links into private `/events/...` pages. Recent account rows use existing protected account-detail routes.

Platform access still gives no wedding role. Finance and memories continue to require existing event-level permissions. All state-changing controls remain the existing authorized workflows with CSRF. This phase adds no new mutation endpoint or audit-writing workflow; audit history is read-only.

## Source audit and database access

Reviewed `AdminController`, `PlatformService`, `AdminDirectory`, `BillingService`, `Access`, `SecurityConfig`, `NotificationService`, `Store`, the admin templates/shared shell, platform migrations, route inventory, database/UI mapping, and permission matrix. Source fields and subscription states were checked against migrations through V129.

A direct read-only attempt to connect using local database configuration failed authentication (SQLSTATE 28P01). Credentials were not printed, changed, or reset. The running application's live schema and actual customer counts could therefore not be verified.

For SQL validation, a separate temporary PostgreSQL 18 cluster was initialized under ignored `target/sa-review-postgres`, bound to `127.0.0.1:55449`. Flyway applied all 100 unchanged migrations to the isolated `sa_review` database. The database test uses this exact URL only, inserts fixture records in a transaction, and always rolls them back. No running application, scheduled tasks, or live migrations are started by that test.

## Changed files

| File | Responsibility |
|---|---|
| `service/SuperAdminOverview.java` | Authorized read-only data model and queries |
| `controller/AdminController.java` | Existing-route overview/directory selection |
| `templates/admin/overview.html` | New overview page |
| `templates/fragments/super-admin.html` | Header, navigation, search, profile and language forms |
| `templates/fragments/admin-icon.html` | Reusable inline SVG icons |
| `templates/fragments/layout.html` | Conditional overview assets/fragments |
| `templates/fragments/admin-sidebar.html` | Directory link for Super Admins |
| `templates/admin/index.html` | Preserve directory selection across filtering/pagination |
| `static/css/super-admin.css`, `static/js/super-admin.js` | Scoped responsive presentation and small interactions |
| `messages.properties`, `messages_km.properties` | Matching bilingual copy |
| `UiPresentationTest.java`, `ui_presentation.mjs` | Extended rendering/browser checks |
| `SuperAdminOverviewTest.java` | Service/controller authorization and directory regression tests |
| `SuperAdminOverviewDatabaseTest.java` | Opt-in isolated PostgreSQL assertions |

Existing landing-page and guest-page work, `.env`, and applied migration source files were preserved.

## Local review and later phases

After loading the updated application classes/resources, sign in as Super Admin and open `/admin`. Check the numbers against your database and existing billing desk. Use `/admin?section=users` to manage accounts. Verify `/admin?section=overview` returns 403 for an ordinary Admin, while their `/admin` directory still works. Test the search, notifications, profile, language switch, collapse/menu controls, and currency-separated totals at 375, 768, and 1440 pixels.

Phase 2 remains the dedicated user/workspace/event/administrator management redesign. Phase 3 remains subscription/billing/promotion/support management redesign. Phase 4 remains settings, maintenance, audit, and authorized export monitoring. The overview links to existing implementations where available; it does not advertise a nonexistent global report-export page or grant access to private event exports. Phase 5 remains full live-role acceptance and final product-wide consistency review; responsive and bilingual checks for Phase 1 are part of this delivery.
