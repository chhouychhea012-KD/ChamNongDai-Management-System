# ChamNongDai redesign implementation record

## Scope delivered

The presentation system now covers 82 existing customer, workspace, settings, audit and platform page templates, plus the shared public and authentication shells. Dedicated workflow changes were made to the dashboard, guests, attendance, invitations, seating, planning/vendors/expenses, tasks/milestones, memories, family contacts, and workspace navigation. Existing QR and payment work was preserved and incorporated; this change does not claim authorship of the pre-existing uncommitted payment backend.

| Area | Result |
|---|---|
| Shared design system | Burgundy, champagne and ivory tokens; local bilingual fonts; consistent controls, cards, tables, badges, focus and reduced-motion behavior |
| Login dashboard | Actual guest counts and attendance progress for authorized weddings; event countdowns; complete reusable feature directory; workspace, member, invitation, settings, billing and authorized family-history shortcuts |
| Navigation | Flat compact sidebar; desktop collapse with accessible names; mobile drawer with keyboard focus management; direct event links; per-wedding feature search |
| Guests | Creation form before results; desktop composer beside directory; visible guest operations; existing search, filters, import, exports and concurrency controls retained |
| Attendance | Actual household/invited/attended summaries and native meter; walk-in form visible while active; no invented absent count |
| Invitations/RSVP | Publishing editor visible; template choices and existing preview, delivery/response data and consent controls retained |
| Seating | Table visualization and actual occupied/capacity meter; existing native assignment and edit controls |
| Chong Dai/QR | Existing integrated quick capture, QR and verification workspace retained; direct dashboard routes and coherent shared surfaces |
| Online payments | Responsive provider configuration cards; connected labels; actual provider availability/disabled states and transaction badges; no simulated payment success |
| Planning | Direct budget, expense, vendor and quotation anchors; actual category allocation/utilization visuals; contact cards; existing approval and financial controls retained |
| Tasks/milestones | Responsive status board before calendar; actual completion meter; direct creation, milestone and calendar navigation; existing assignments and status forms |
| Memories | Existing private thumbnails, preview and upload progress retained; caption search combined with type filters and clear no-results feedback |
| Family | Authorized contact cards with direct history filtering |
| Workspace/settings | Direct member/invitation anchors and permission-aware dashboard links; long settings and operations pages gain section shortcuts without hiding forms |
| Platform administration | Separate existing admin shell retained; consistent shared surfaces and icons across all 17 admin pages |
| Public/auth | Shared visual treatment applied while retaining local generated wedding illustration, bilingual content and working registration/login forms |

## Navigation reductions

These are destination paths from the login dashboard; no financial confirmation was removed.

| Workflow | Previously | Now |
|---|---|---|
| Guest groups | Open wedding, then groups (2 destination clicks) | Direct feature card (1) |
| Vendor directory / expenses | Open wedding, open planning, scroll to section (2 destination clicks plus scrolling) | Direct section link (1) |
| Workspace billing | Workspaces, workspace, billing (3) | Direct workspace billing card (1) |
| Family gift history | Workspaces, workspace, family history (3) | Authorized direct history card (1) |
| Guest operations | Expand tools before following a link | Tools visible |
| Walk-in check-in / invitation editor | Expand form | Form visible when authorized and available |
| Task management | Calendar appears before the task board | Board appears first; calendar remains directly accessible |

Guests, recording, attendance and some other common destinations already had partial dashboard shortcuts before this change; those are preserved and expanded, not presented as newly reduced clicks.

## Validation actually executed

- Full Maven suite: 163 tests discovered, 44 passed, 119 explicitly skipped, zero failures/errors. Skipped tests require opt-in database or HTTP environments.
- Final template/locale refresh: 17 tests passed, zero failures/errors. Real Thymeleaf renders include all seven wedding roles, delegated readers, disabled ceremony modules, workspace billing/history boundaries, guest creation, seating, tasks, planning, invitations, memories and unavailable payment providers in English and Khmer.
- JavaScript syntax: node --check for app.js and the browser acceptance script.
- Headless Chrome: 145 combinations passed (29 rendered pages at 375, 390, 768, 1024 and 1440px), zero page overflow or JavaScript exceptions. Checks cover English/Khmer, stylesheet/image loading, direct section anchors, feature search, sidebar collapse, mobile keyboard containment, no-JavaScript navigation, reduced motion, native form validation, actual numeric meters and disabled payment-provider availability. Results: docs/redesign-evidence/browser-results.json.
- git diff --check for src and docs: passed.

Browser pages are rendered by the real Thymeleaf engine with synthetic test models, then served with a restrictive Content Security Policy. Fixture names and numbers are test data only; no mock data was introduced into production templates or controllers.

Representative screenshot index: [docs/redesign-evidence/README.md](redesign-evidence/README.md).

## Preservation and remaining verification

- No .env changes, database reset, data deletion, applied migration edits, new tables, JPA/Hibernate, replacement authentication or replacement financial business logic were introduced.
- Existing uncommitted controllers, payment services, migrations and security changes were left in place. They still need their own integration review.
- Database integration, live login/session enforcement, actual form POST round trips, bank callbacks and private media HTTP authorization were not executed in this redesign run. Their optional tests are reported as skipped; render/browser tests cannot certify them.
- The two updated service queries reuse existing tables/columns and permission meanings. Their live PostgreSQL execution remains part of the skipped integration coverage.
- Browser media fixtures cover the empty upload state; real video upload, storage authorization and bank-provider interoperability still require a configured test environment.
- Existing generated wedding illustration is retained with its honest disclosure. No real-customer photography, testimonials, awards or usage figures were invented.
- No independent WCAG conformance audit, real-device testing or production performance certification is claimed.

## Files changed by this redesign

Shared implementation:

- src/main/resources/static/css/product-system.css
- src/main/resources/static/js/app.js
- src/main/resources/templates/fragments/feature-directory.html
- src/main/resources/templates/fragments/nav-icons.html
- src/main/resources/templates/fragments/layout.html
- src/main/resources/templates/fragments/auth-layout.html
- src/main/resources/templates/fragments/sidebar.html
- src/main/resources/templates/fragments/event-nav.html
- src/main/resources/templates/fragments/admin-sidebar.html
- src/main/resources/messages.properties
- src/main/resources/messages_km.properties
- src/main/resources/static/vendor/lucide/LICENSE
- src/main/resources/static/vendor/lucide/SOURCE.md
- src/main/java/com/assignment/chamnongdai/service/DashboardService.java
- src/main/java/com/assignment/chamnongdai/service/WorkspaceService.java
- src/test/java/com/assignment/chamnongdai/config/UiPresentationTest.java
- src/test/acceptance/ui_presentation.mjs
- docs/redesign-evidence/README.md and five representative PNG screenshots
- docs/CHAMNONGDAI-COMPLETE-REDESIGN-PLAN.md
- docs/CHAMNONGDAI-DESIGN-SYSTEM.md
- docs/CHAMNONGDAI-REDESIGN-IMPLEMENTATION.md

Page templates (shared presentation scope applies throughout; dedicated behavior is described above):

- src/main/resources/templates/admin/account.html
- src/main/resources/templates/admin/audit.html
- src/main/resources/templates/admin/billing.html
- src/main/resources/templates/admin/bulk.html
- src/main/resources/templates/admin/ceremony-types.html
- src/main/resources/templates/admin/content.html
- src/main/resources/templates/admin/directory.html
- src/main/resources/templates/admin/health.html
- src/main/resources/templates/admin/index.html
- src/main/resources/templates/admin/notice-deliveries.html
- src/main/resources/templates/admin/overview.html
- src/main/resources/templates/admin/plans.html
- src/main/resources/templates/admin/retention.html
- src/main/resources/templates/admin/role-catalog.html
- src/main/resources/templates/admin/settings.html
- src/main/resources/templates/admin/support.html
- src/main/resources/templates/admin/ticket.html
- src/main/resources/templates/audit/anomalies.html
- src/main/resources/templates/audit/detail.html
- src/main/resources/templates/dashboard/calendar.html
- src/main/resources/templates/dashboard/index.html
- src/main/resources/templates/dashboard/new-event.html
- src/main/resources/templates/dashboard/notice-settings.html
- src/main/resources/templates/dashboard/notifications.html
- src/main/resources/templates/dashboard/phone.html
- src/main/resources/templates/dashboard/profile.html
- src/main/resources/templates/dashboard/review-detail.html
- src/main/resources/templates/dashboard/reviews.html
- src/main/resources/templates/event/analytics.html
- src/main/resources/templates/event/approvals.html
- src/main/resources/templates/event/attendance.html
- src/main/resources/templates/event/audit.html
- src/main/resources/templates/event/bank-qr.html
- src/main/resources/templates/event/bank.html
- src/main/resources/templates/event/cash-history.html
- src/main/resources/templates/event/cash.html
- src/main/resources/templates/event/chamnongdai.html
- src/main/resources/templates/event/decision-policies.html
- src/main/resources/templates/event/expense-search.html
- src/main/resources/templates/event/export-jobs.html
- src/main/resources/templates/event/files.html
- src/main/resources/templates/event/gift-detail.html
- src/main/resources/templates/event/gifts.html
- src/main/resources/templates/event/group-preview.html
- src/main/resources/templates/event/groups.html
- src/main/resources/templates/event/guest-detail.html
- src/main/resources/templates/event/guest-import.html
- src/main/resources/templates/event/guests.html
- src/main/resources/templates/event/handover-receipt.html
- src/main/resources/templates/event/invitations.html
- src/main/resources/templates/event/item-custody.html
- src/main/resources/templates/event/items.html
- src/main/resources/templates/event/journal.html
- src/main/resources/templates/event/memories.html
- src/main/resources/templates/event/overview.html
- src/main/resources/templates/event/paper-intake.html
- src/main/resources/templates/event/payments.html
- src/main/resources/templates/event/planning.html
- src/main/resources/templates/event/qr.html
- src/main/resources/templates/event/rates.html
- src/main/resources/templates/event/receipt.html
- src/main/resources/templates/event/record.html
- src/main/resources/templates/event/report-catalog.html
- src/main/resources/templates/event/reports.html
- src/main/resources/templates/event/roles.html
- src/main/resources/templates/event/seating-print.html
- src/main/resources/templates/event/seating.html
- src/main/resources/templates/event/setup.html
- src/main/resources/templates/event/shift-receipts.html
- src/main/resources/templates/event/stations.html
- src/main/resources/templates/event/tasks.html
- src/main/resources/templates/event/team.html
- src/main/resources/templates/settings/master.html
- src/main/resources/templates/settings/preferences.html
- src/main/resources/templates/workspace/billing.html
- src/main/resources/templates/workspace/detail.html
- src/main/resources/templates/workspace/history-versions.html
- src/main/resources/templates/workspace/history.html
- src/main/resources/templates/workspace/index.html
- src/main/resources/templates/workspace/invoice.html
- src/main/resources/templates/workspace/quote.html
- src/main/resources/templates/workspace/roles.html

## Commands executed

```powershell
mvn -o -B -ntp "-Dmaven.repo.local=.m2/repository" test
mvn -o -B -ntp "-Dmaven.repo.local=.m2/repository" resources:resources surefire:test "-Dtest=UiPresentationTest,LocaleCoverageTest"
node --check src/main/resources/static/js/app.js
node --check src/test/acceptance/ui_presentation.mjs
node src/test/acceptance/ui_presentation.mjs
git diff --check -- src docs
```

The first Maven attempts encountered repository access/missing-plugin problems. An authorized online run downloaded the missing artifacts; subsequent verification passed. Generated Maven cache additions were moved to target/redesign-maven-cache and tracked cache metadata was restored. A future offline run requires an equivalently populated dependency cache.
