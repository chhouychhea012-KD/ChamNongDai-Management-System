# ChamNongDai — ចំណងដៃ
## Master MVP & Full Product Implementation Handout for Codex

| Document field | Value |
|---|---|
| Product | Digital Gift & Ceremony Management Platform |
| Khmer product | ប្រព័ន្ធគ្រប់គ្រងការកត់ចំណងដៃអាពាហ៍ពិពាហ៍ |
| Specification | v2.0 — proposed implementation target |
| Source baseline | ChamNongDai-SpringMVC-MVP.zip, existing v1.0.0-SNAPSHOT |
| Stack | Java 21, Spring Boot MVC, Maven, Thymeleaf, Bootstrap 5, PostgreSQL |
| Architecture | Server-rendered modular monolith; no separate frontend / REST API required |
| Language | English and Khmer (en, km) |
| Default timezone | Asia/Phnom_Penh |
| Scope | 48 modules, 335 numbered functional requirements, phased delivery |

> **Read this entire file before modifying the code.** The 48 modules below are the desired product scope, not a claim that they already work. Core MVP means the first operational release; all subsequent phases are part of the requested full product backlog. Implement the whole backlog incrementally, without weakening core financial correctness or security. Mark external integration prerequisites explicitly rather than simulating successful production transactions.

## 1. Codex operating instructions

1. Inspect the existing repository, `pom.xml`, Java files, Thymeleaf pages, SQL migrations, test code, README and previous `docs/STATUS.md`. Run `git status`; preserve unrelated user changes. If the repository is not present, extract the supplied Spring MVC ZIP first. Do not replace it with the earlier Node/SQLite version.
2. Establish a baseline: verify JDK/Maven versions, dependency resolution, PostgreSQL connectivity, Flyway migration and `mvn clean verify`. Record actual output and failures in `docs/IMPLEMENTATION-STATUS.md`. Fix compilation and migration problems first. The existing archive was statically checked, not verified in a real Spring/PostgreSQL/browser runtime.
3. Maintain a feature matrix keyed by module IDs M01–M48 and the feature IDs below. Status values: NOT_STARTED, IN_PROGRESS, IMPLEMENTED, TESTED, BLOCKED_EXTERNAL, DEFERRED_APPROVED. A working template alone is not an implemented feature: include persistence, authorization, validation, business workflow and tests. Only mark TESTED after actual execution passes.
4. Implement in dependency order (see release phases). Keep the application runnable after each change. Use small reviewable changes; do not discard existing records or rewrite applied migrations. Add `V2__...sql` and later migrations. Test clean install AND upgrading existing V1 data. Back up before destructive operations; never use production credentials or data in tests.
5. Use `@Controller`, `@RequestMapping`, `@GetMapping`, `@PostMapping`, `@ModelAttribute`, `@Valid`, `BindingResult`, `@PathVariable`, `@RequestParam`, `Model`, `RedirectAttributes`; return Thymeleaf views. Mutations are POST actions with CSRF and Post/Redirect/Get. Use strongly typed form DTOs and constructor injection. Move business logic and SQL out of controllers. Do not introduce React, Next.js, WebFlux or a separate API frontend. Use JavaScript for progressive enhancement only (search submit, previews, QR scanner, charts, interactive editor where needed).
6. Keep Spring Security enabled; enforce platform, workspace, event, record ownership, permission and lifecycle on the server for every read/write/export. Never solve access errors by disabling security, CSRF, constraints or audit triggers. No secrets in source or logs. No public financial lookup.
7. Use PostgreSQL transactions, constraints, locking and append-only postings for financial operations. Use `BigDecimal`; never `float` or `double` for money. Every business action must be idempotent where retries could duplicate side effects.
8. Implement UI using Bootstrap 5 and custom CSS with reusable `th:fragment` templates, real database data, responsive and accessible behavior, bilingual messages, empty/error/loading states and server-side validation. Do not present sample dashboard numbers as live data or create dead navigation links.
9. Verify each module using positive, negative, cross-tenant and applicable concurrency tests. Run real PostgreSQL integration tests, MVC/CSRF tests and browser flows. Do not claim a test ran if it did not. If credentials, email/SMS, bank integrations or browser infrastructure are unavailable, implement safe interfaces and configuration, clearly disable production actions and record the blocker; do not invent provider endpoints or successful payments.
10. Finish with source, migrations, documentation, tests, fixture data, deployment configuration, release notes, known limitations and a feature-to-test traceability matrix. The user wants working features, not a plan-only response from Codex.

## 2. Business purpose and scope

Replace traditional handwritten Cambodian wedding gift books with a private, reliable digital system. Support gifts from attendees, non-attendees, households, friends and relatives; preserve original USD/KHR amounts; coordinate multiple cashiers and reception staff; reconcile physical cash; retain family history. Extend to engagement, housewarming and other ceremonies after core wedding workflows are stable. A gift is voluntary, not debt, an invoice, a compulsory repayment or a measure of a guest's worth. No platform custody, settlement or money transmission is required. A wedding accounting rate is a reporting convention, not an actual exchange of cash.

### Product surfaces

| Portal | Audience | Primary actions |
|---|---|---|
| Public website | Anonymous visitor | Learn, contact, register, login |
| Platform administration | Super Admin / Admin | Accounts, metadata, configuration, operations, billing |
| Client workspace | Family, couple, planner | Events, team, preparation, finances, reports |
| Cashier portal | Assigned cashier | Open shift, record gift, own records, handover, count |
| Reception portal | Assigned receptionist | Guest lookup, walk-ins, attendance, seating |
| Finance portal | Authorized reviewer | Payment verification, cash custody, adjustments, reports |
| Guest invitation portal | Token-authorized invitee | Own invitation, RSVP, optional payment instructions |

### Release scope and baseline status

P0 = core operational release (must pass all financial and security gates). P1 = enhanced operational experience. P2 = planning and family history. P3 = commercial expansion and provider integrations. Baseline descriptions below refer to the existing archive and its handout, not verified runtime results. Core modules may include follow-up enhancements that are explicitly marked with a later priority. All 48 modules are planned deliverables; provider-dependent functionality is conditional on actual access and compliance review.

## 3. Existing repository: preserve and improve

Existing package: `com.assignment.chamnongdai`. Existing application uses Spring Boot 4.2.0 in its POM, Java 21, JDBC (`JdbcTemplate` / `Store`), Flyway and PostgreSQL. Retain these choices unless build verification reveals a compatibility blocker. Confirm actual available dependencies before changing versions. Do not assume a starter artifact exists because it appears in a generated plan. Bootstrap 5 styling, shared `shell(title, content)` template, Spring Security form login, BCrypt and CSRF are the baseline.

Existing classes: `ChamNongDaiApplication`, `BootstrapAdmin`, `SecurityConfig`, `Access`, `PublicController`, `DashboardController`, `EventController`, `AdminController`, `ViewAdvice`, `AccountService`, `WeddingService`, `FinanceService`, `Rules`, `Store`. Existing tests: `RulesTest`, `DatabaseWorkflowTest`.

V1 tables: `app_user`, `wedding`, `event_member`, `guest_group`, `guest`, `station`, `cashier_shift`, `gift`, `payment`, `gift_item`, `adjustment`, `ledger_entry`, `cash_movement`, `handover`, `audit_log`. Preserve IDs and relationships. Existing event transaction serialization, composite event FKs, unique payment references, open-shift uniqueness and immutable ledger/audit controls should be retained or strengthened. Inspect actual migration before adding a new column/index. Existing source uses a simpler lifecycle, no true organization tenancy, fixed permissions, capped search results, TSV paste, CSV/browser print, manual digital verification, external cash handover, partial Khmer labels and no full notification/billing/account recovery system.

### Existing MVC route compatibility

- Public: GET `/`, `/about`, `/login`, `/register`; POST `/register`, `/login`, `/logout`.
- Client: GET `/dashboard`, `/events/new`, `/profile`; POST `/events`.
- Event GET prefix `/events/{event}`: overview, `/guests`, `/team`, `/record`, `/gifts`, `/gifts/{gift}`, `/cash`, `/approvals`, `/reports`, `/reports/csv`, `/audit`.
- Event POST prefix: `/edit`, `/status`, `/guests/save`, `/guests/check-in`, `/guests/import`, `/groups`, `/team/add`, `/team/remove`, `/stations`, `/record`, `/payments/verify`, `/adjustments/request`, `/adjustments/review`, `/cash/open`, `/cash/close`, `/cash/handover`, `/cash/handover/review`, `/cash/variance/review`.
- Admin: GET `/admin`, `/admin/audit`; POST `/admin/users/create`, `/admin/users/{id}/status`.

Keep compatible aliases or redirect old GET pages to the new canonical page. For legacy POST routes keep CSRF and authorization, delegate to the same service and preserve PRG behavior. No GET route may change business state.

## 4. Roles, permissions and data boundaries

| Role | Scope | Policy |
|---|---|---|
| VISITOR | anonymous | Public pages only, invitation access via limited token |
| CLIENT | platform account | Create own/authorized workspace events; assigned events only |
| ADMIN | platform | Manage eligible clients and support; aggregate metadata only |
| SUPER_ADMIN | platform | Manage eligible admins, platform configuration/audit; no automatic wedding financial access |
| WORKSPACE_OWNER | workspace | Workspace membership, policies and authorized resources; explicit event access for private gifts |
| WORKSPACE_ADMIN | workspace | Delegated workspace management; no implicit financial access |
| OWNER | event | Event ownership, team, authorized financial views, completion |
| MANAGER | event | Preparation, guests, operations, authorized review and reporting |
| FINANCE | event | Verify actual payments, approve independent requests, reconcile and report |
| CASHIER | event | Own shift, own gifts, quick guest creation, request adjustments/handover |
| RECEPTION | event | Guest directory, check-in, seating; no gift amounts |
| FAMILY_MEMBER | event | Explicitly granted limited views; no default financial exposure |
| VIEWER | event | Read-only explicitly permitted views; no export by default |
| GUEST | invitation token | Own invitation and RSVP only; no guest book or staff functions |

Platform role is not event membership. Public registration always creates CLIENT. Use an explicit membership join and permission resolver; deny by default. A role may be built-in or custom, but custom grants cannot exceed the delegator's grantable permissions; protect SUPER_ADMIN and OWNER invariants. A user may hold separate roles in separate events. Apply scope to aggregate counts and search autocomplete as well as writes. Disabled memberships/accounts take effect on subsequent requests and revoke sessions as appropriate. Administrative support access to private data, if implemented, must be exceptional, time-limited, consented/authorized, audited and revocable. Do not silently add admin impersonation.

| Permission | Owner | Manager | Finance | Cashier | Reception | Viewer |
|---|---|---|---|---|---|---|
| event.read | yes | yes | yes | yes | yes | yes |
| event.update / activate | yes | yes | no | no | no | no |
| event.team.manage / complete | yes | no | no | no | no | no |
| guest.read / manage | yes | yes | read only* | limited | yes | read only* |
| guest.checkin | yes | yes | no | yes | yes | no |
| gift.create | yes | yes | no | yes | no | no |
| gift.read.all | yes | yes | yes | no | no | explicit grant |
| gift.read.own | yes | yes | yes | yes | no | no |
| payment.verify | yes | yes | yes | no | no | no |
| cashier.shift.open/close | own | own | no by default | own | no | no |
| cash.review | yes | yes | yes | no | no | no |
| adjustment.request | yes | yes | yes | own | no | no |
| approval.decide | yes | yes | yes | no | no | no |
| report.read/export | yes | yes | yes | own summary only | attendance only | read explicit |
| audit.read | yes | yes | yes (event) | own history | no | no |

\* Least-privilege guest fields only; financial reports may contain permitted giver name. Viewer financial access must be explicit; this is a proposed tightening of the baseline. Approval requires independent actor even if role permits both actions. For digital verification, verifier must have independently confirmed the bank transaction; require a different actor from recorder for material transactions (default: all digital confirmations).

Permission namespaces: `platform.user.*`, `platform.role.*`, `workspace.member.*`, `event.read/update/activate/complete/archive`, `event.team.manage`, `guest.read/create/update/import/export/checkin`, `invitation.publish`, `rsvp.manage`, `seating.manage`, `gift.create/read.all/read.own`, `gift.item.manage`, `payment.verify/reject`, `currency.manage`, `cashier.shift.open/close`, `cash.handover.request/confirm/review`, `cash.reconcile`, `adjustment.request`, `approval.decide`, `report.read/export`, `audit.read`, `setting.manage`, `billing.manage`. Seed actual individual keys; no wildcard grants in user-editable role editor. For every module below declare fine-grained actions and test each.

## 5. Global domain and financial rules (non-negotiable)

### 5.1 Event state machine

| From | To | Actor and gate |
|---|---|---|
| DRAFT | PREPARING | Owner/manager; required basic event fields |
| PREPARING | READY | All mandatory readiness checks satisfied |
| READY | PREPARING | Invalidate readiness if critical configuration changes |
| READY | ACTIVE | Authorized activation, confirmed currency/rate, enabled staff, usable station and independent reviewer |
| ACTIVE | RECONCILING | Owner/manager; stop new gifts and new shifts |
| RECONCILING | COMPLETED | Owner; no pending payments, financial adjustments, handovers or open/review shifts; approved final report and reconciliation |
| COMPLETED | ARCHIVED | Owner; immutable report snapshot exists |
| DRAFT/PREPARING/READY | CANCELLED | Owner; reason, no confirmed receipts/open cash obligations |

`CANCELLED` is not deletion. If active event is interrupted, enter reconciliation instead of deleting or cancelling financial records. `COMPLETED` and `ARCHIVED` are read-only for ordinary actions. Optional exceptional amendment requires explicit permission, independent approval, linked corrective posting and a new report/reconciliation version; preserve the old snapshot. Do not enable arbitrary reopening. A guest list of zero may be allowed for walk-in-only events. Do not require all invited guests to attend or give. Existing ACTIVE/COMPLETED rows migrate without forcing retroactive readiness; document grandfathered checks.

### 5.2 Guest and gift independence

A guest may attend without giving and may give without attending. Household invitations count expected people and actual people independently of the number of invitation records. Preserve original display name and wedding side snapshots for gifts. Name is not unique; detect probable duplicates with normalized name/phone/side and explicit override, never merge automatically. Guest archive cannot erase financial references. A single gift can have multiple payments and items; a single guest may have multiple gifts. Shared gifts count once. Nonmonetary items are separate from money; optional valuation is labeled and excluded from cash and gift-receipt totals. Promises are optional notes only, not receivables.

### 5.3 Money, currency, exchange rates

- Store currency and original amount for each payment and ledger entry, with USD 2 decimals, KHR integer precision. Use PostgreSQL NUMERIC and Java BigDecimal; reject negative new receipts, unsupported currency, invalid scale, nonfinite or over-limit values. Zero allowed for unused form lines only, never a posted payment. Use explicit bounded precision/maximum based on schema; do not silently round invalid inputs.
- Require positive KHR-per-USD accounting rate; use example 4000 only in fixtures. Store effective date and immutable rate snapshot on payment; ledger entries use same historical rate for reversals/refunds/corrections of that payment. Actual separate future payments use then-current configured rate. Do not rewrite history when settings change. Use high precision intermediate division (document scale, e.g. 12) and HALF_UP final reporting rounding to 2 decimals for USD and 0 for KHR. Define and test sum-then-round consistency across dashboards and exports.
- Confirmed net gift totals = sum of signed gift ledger entries per currency. USD-equivalent = sum(USD signed amount) + sum(KHR signed amount / entry's rate); KHR-equivalent = sum(KHR) + sum(USD × entry's rate). Pending/rejected payments, opening cash, internal/external custody transfers, budget commitments and nonmonetary estimates do not count. Do not sum both the payment table and ledger. Show original currencies alongside estimates.
- Example: confirmed USD 50 + KHR 100000 at 4000 => USD equivalent 75.00. Later rate change does not alter that historical value. Mixed cash/digital payment can be partly confirmed; count only posted lines.

### 5.4 Payment / gift transitions and posting

Payment status: PENDING -> CONFIRMED or REJECTED. Cash is confirmed only on actual receipt and authorized open shift. Bank/QR starts pending; verify against real bank statement or authenticated provider record. A screenshot alone is not proof. Reversal and refunds change net balances via immutable postings; derive effective partial/full refund status without destroying original payment. Gifts derive financial status: DRAFT, PENDING_VERIFICATION, PARTIALLY_CONFIRMED, CONFIRMED, REJECTED/VOIDED, PARTIALLY_REFUNDED, REFUNDED; include independent nonmonetary receipt status and adjustment indicators so a correction request does not hide confirmed totals. Rejected lines are not income. A refund may never exceed remaining net confirmed amount, including outstanding reservations. Corrections of recording mistakes are not physical refunds. A full void reverses a mistake, not money paid back; if actual return, use refund workflow.

Transaction algorithm: authenticate actor; resolve event scope and permission; lock event/payment/shift as required; validate lifecycle, fields, amount, FX, open shift; reserve idempotency key and normalized request hash (same actor/key/payload returns original result; different payload rejected); validate bank reference uniqueness within receiving account/provider scope, allow same name not same actual transfer; insert gift and lines; append exactly one confirmed receipt posting per confirmed line; append cash movement for cash only; persist audit/outbox in same transaction; commit; redirect to existing gift. Roll back on any failure. Unique constraints are final defense against races. Verification/approval/refund actions use compare-and-set state and unique source posting keys. Repeated clicks, concurrent confirmations and worker redelivery must not double-post. Never produce success on failed/unknown commit; retry with original key.

### 5.5 Cash custody and reconciliation

Use `cashier_shift`, `cash_movement` plus central custody account/transfer records. One active/review shift per station; one active/review shift per cashier per event unless documented exception. Opening cash is custody, not gift income. Record by currency. Expected = opening + cash gift receipts + signed recording corrections + confirmed inbound handovers − confirmed outbound handovers − actual cash refunds − approved other cash outflows (if budget feature explicitly linked). Cash variance = actual − expected. Positive = overage, negative = shortage. Bank payments are not physical cash. A transfer records source and destination; internal transfers post two linked opposing custody movements atomically, external transfer posts departure plus documented receipt acknowledgment. Pending transfer reserves availability to avoid overcommit; only receiver confirmation and required review post it. Opening balance cannot be counted again as inbound transfer. Track custody for closed shifts: cash remaining at close must be handed to a custodian or recorded as closing retained custody; never lose it by changing status.

Shift state OPEN -> REVIEW -> CLOSED (zero variance may close directly if no pending operations; all close records still audited). Cashier submits count by currency; freeze shift; block closure if pending cash operations. Discrepancy reason + independent review mandatory; rejection returns to OPEN or recount state without silently changing recorded counts. Review approval records discrepancy separately, does not invent new gift income. Version counts/reconciliation. Correcting an original cash record normally requires original open shift; post-close correction must create controlled amendment linked to old count, with real custody impact assessed separately. Refund requests reserve amount; approval authorizes payment but does not prove cash returned. Record physical execution by authorized custodian (or verified digital refund reference), then post refund once; if execution fails/cancelled release reservation. Baseline combines review and execution; refactor explicitly. No cashier shift required for digital verification itself.

### 5.6 Approval and audit state

Approval: DRAFT -> PENDING -> APPROVED / REJECTED / REVISION_REQUIRED / CANCELLED. Revision creates new version and re-submits. Only pending requests can be decided; store maker, reviewer, target version, proposed values, reason, timestamps and evidence. Do not self-approve sensitive operations; no approval if target changed or reviewer lost permission. Lock target and request; apply effect and audit atomically where effect is immediate, otherwise mark APPROVED_AWAITING_EXECUTION and post only upon verified execution. Rejection/cancellation must never change financial ledger. Use typed target reference and event/workspace consistency, not an unvalidated generic ID.

Audit events append-only with actor, scope, entity, action, UTC timestamp, correlation ID, sanitized before/after values and reason. Avoid secrets, full bank data, passwords, tokens and unnecessary personal data. Runtime database role cannot mutate posted ledger/audit; maintenance privileges must be separately controlled. Generate versioned final report from consistent transaction snapshot, store totals, parameters, rate policy, hash, approver and generated date; export from snapshot for completed events. Ordinary reads cannot mutate financial or audit business state (access/export logs may be separately appended where appropriate).

## 6. Module-by-module functional requirements

Each feature row is a requirement with a stable ID. All routes below are proposed MVC page/action groups; event-relative paths are under `/events/{event}`. `GET` loads pages, `POST` executes actions, no arbitrary JSON API. Reuse existing routes where possible. Tables named as existing or proposed are logical persistence requirements, not ready-to-run DDL. Global rules above apply to every module, including access checks and lifecycle validation.

### Module inventory and delivery baseline

| Module | Name | Priority | Existing source / gap |
|---|---|---|---|
| M01 | Public Website — គេហទំព័រសាធារណៈ | P0 | Home and about exist; expanded content is new |
| M02 | Authentication — ការចូលប្រើប្រាស់ | P0 | Register/login/logout/session/BCrypt exist; recovery, verification and MFA missing |
| M03 | User Profile — ព័ត៌មានផ្ទាល់ខ្លួន | P0 | Profile read exists; edit and preferences new |
| M04 | User Management — អ្នកប្រើប្រាស់ | P0 | Directory/create/status actions exist; pagination and lifecycle enhancement |
| M05 | Roles & Permissions — តួនាទី និងសិទ្ធិ | P0 | Fixed event/platform role checks exist; custom permission editor P1 |
| M06 | Workspace & Organization — អង្គភាព | P0 | New; migrate event-only ownership to tenant hierarchy |
| M07 | Client Dashboard — ផ្ទាំងគ្រប់គ្រងអតិថិជន | P0 | Owned/assigned event list exists; dashboard expansion |
| M08 | Wedding Event Management — កម្មវិធីអាពាហ៍ពិពាហ៍ | P0 | Create/edit/basic lifecycle exist; expanded states and setup needed |
| M09 | Ceremony Types — ប្រភេទកម្មវិធី | P2 | New |
| M10 | Bride & Groom — កូនក្រមុំ និងកូនកំលោះ | P0 | Couple names exist; rich profile P1 |
| M11 | Event Readiness — ការត្រៀមលក្ខណៈ | P0 | Basic activation checks exist; full checklist new |
| M12 | Event Team — ក្រុមការងារ | P0 | Existing account assignment/removal; invitations/scheduling P1 |
| M13 | Guest Management — ភ្ញៀវ | P0 | Add/edit/search/duplicate warning exist; pagination and richer fields needed |
| M14 | Guest Groups & Relationships — ក្រុមភ្ញៀវ | P0 | Custom group create/list exists; relationship and group management expansion |
| M15 | Guest Import & Export — នាំចូល/នាំចេញភ្ញៀវ | P0 | TSV paste exists; native XLSX/CSV and preview new |
| M16 | Digital Invitations — ធៀបការឌីជីថល | P1 | New |
| M17 | RSVP — បញ្ជាក់វត្តមាន | P1 | New |
| M18 | Attendance & Check-in — វត្តមានភ្ញៀវ | P0 | Manual actual count exists; QR/history P1 |
| M19 | Seating & Tables — តុភ្ញៀវ | P1 | New |
| M20 | Gift Recording — កត់ចំណងដៃ | P0 | Mixed currency cash/digital/item and UUID exist; harden workflow |
| M21 | Digital Gift Book — សៀវភៅចំណងដៃ | P0 | List/detail/name-side filter exist; full queries and exports needed |
| M22 | Non-monetary Gifts — ចំណងដៃជាវត្ថុ | P0 | Free-text item exists; structured inventory P1 |
| M23 | Gift Receipts — បង្កាន់ដៃ | P0 | Printable acknowledgment exists; versioned receipt/PDF P1 |
| M24 | Historical Gift Management — ប្រវត្តិចំណងដៃ | P2 | New |
| M25 | Outgoing Gifts — ចំណងដៃដែលបានចូលរួម | P2 | New |
| M26 | Payment Management — ការទូទាត់ប្រាក់ | P0 | Cash/digital pending and verification exist; richer evidence and status |
| M27 | Currencies & Exchange Rates — រូបិយប័ណ្ណ | P0 | USD/KHR precision and snapshots exist; rate history/settings expansion |
| M28 | Financial Ledger — បញ្ជីហិរញ្ញវត្ថុ | P0 | Append-only signed ledger and constraints exist; refactor source traceability |
| M29 | Bank Account & KHQR — គណនីធនាគារ និង KHQR | P1 manual / P3 provider | New; baseline manual digital reference only |
| M30 | Recording Stations — កន្លែងកត់ចំណងដៃ | P0 | Station creation/list and uniqueness exist; station CRUD/assignments |
| M31 | Cashier Shifts — វេនអ្នកកត់ចំណងដៃ | P0 | Open/close, count and variance review exist; richer history and custody |
| M32 | Cash Handover — ការប្រគល់សាច់ប្រាក់ | P0 | External custodian request/review exists; full custody transfer enhancement |
| M33 | Cash Reconciliation — ផ្ទៀងផ្ទាត់សាច់ប្រាក់ | P0 | Expected/actual and variance review exist; versioned count/rejection/central custody |
| M34 | Corrections & Refunds — កែតម្រូវ និងបង្វិលប្រាក់ | P0 | Signed adjustment/refund requests exist; split execution from approval |
| M35 | Budget — ថវិកា | P2 | New |
| M36 | Expenses — ចំណាយ | P2 | New |
| M37 | Vendors & Suppliers — អ្នកផ្គត់ផ្គង់ | P2 | New |
| M38 | Wedding Timeline & Tasks — ផែនការ និងភារកិច្ច | P2 | New |
| M39 | Approval Center — មជ្ឈមណ្ឌលអនុម័ត | P0 | Specialized pending payment/adjustment/handover/variance views exist; shared engine |
| M40 | Notifications — ការជូនដំណឹង | P1 | New |
| M41 | Dashboard & Analytics — វិភាគទិន្នន័យ | P0 | Basic event stats exist; charts/filters/performance expansion |
| M42 | Reports & Export — របាយការណ៍ | P0 | CSV/browser print exist; native XLSX/PDF and full report library new |
| M43 | Completion & Archive — បញ្ចប់ និងរក្សាទុកកម្មវិធី | P0 | Completion/archive gates exist; snapshot and controlled amendment enhancement |
| M44 | Audit Logs — កំណត់ត្រាសកម្មភាព | P0 | Append-only event/platform history exists; diffs/export/traceability |
| M45 | Super Admin & Admin — គ្រប់គ្រងប្រព័ន្ធ | P0 | Basic counts, directory, account actions and audit exist; expanded control center |
| M46 | System Settings & Master Data — ការកំណត់ប្រព័ន្ធ | P0 | Basic event FX/settings exist; full scoped settings new |
| M47 | Security, Backup & Recovery — សុវត្ថិភាព និងម្រុងទុក | P0 | Session/CSRF/BCrypt and DB controls exist; production hardening and tested recovery needed |
| M48 | Subscription & Billing — កញ្ចប់សេវាកម្ម | P3 | New; commercial features after validated core |

### A. Public Website & Identity

#### M01 — Public Website — គេហទំព័រសាធារណៈ

**Priority:** P0  
**Baseline:** Home and about exist; expanded content is new  
**Authorized actors:** Visitor / platform content admin  
**MVC pages/actions:** /; /about; /features; /pricing; /faq; /contact; /help; /privacy-policy; /terms  
**Persistence:** site_page, faq, support_request, legal_document_version

| Feature ID | Implementation requirement |
|---|---|
| M01-F01 | Landing page: hero, bilingual brand, product benefits, workflow steps, responsive CTA to registration; real product screenshots only when available. |
| M01-F02 | About, features and help: explain preparation, gifts, reconciliation, history; searchable FAQ and task-based help pages. |
| M01-F03 | Pricing page: published plans and limits only; hide purchase action until billing enabled. |
| M01-F04 | Contact form: name, email, subject, message, validation, spam/rate protection, support inbox and confirmation without leaking contact data. |
| M01-F05 | Privacy and terms: versioned, owner-reviewed policy content; record required acceptance at registration; no invented legal promises. |
| M01-F06 | Language switch: persist locale in session/account; translated navigation, forms, errors, help and metadata. |
| M01-F07 | SEO and accessibility: semantic headings, title/description, sitemap for public pages only, responsive menu, keyboard and screen-reader labels. |
| M01-F08 | Publish content: platform admin manages draft/published content; sanitize rich text; no private data on public pages. |

**Working flow:** Visitor browses features -> registers or submits contact request -> receives appropriate page confirmation -> enters client onboarding only after authentication.

**Acceptance criteria:** Anonymous visitor can browse public pages but cannot fetch event data, report files or admin pages. Contact form validates/rate-limits; English/Khmer pages render on mobile.

#### M02 — Authentication — ការចូលប្រើប្រាស់

**Priority:** P0  
**Baseline:** Register/login/logout/session/BCrypt exist; recovery, verification and MFA missing  
**Authorized actors:** Visitor, authenticated user, security admin  
**MVC pages/actions:** /register; /login; /logout; /verify-email; /forgot-password; /reset-password; /account/security  
**Persistence:** app_user; verification_token, password_reset_token, login_attempt, user_session, mfa_credential, recovery_code

| Feature ID | Implementation requirement |
|---|---|
| M02-F01 | Register: validated unique normalized email, display name, optional phone, password and confirmation; always CLIENT; accept current terms. |
| M02-F02 | Email verification: single-use hashed token with expiry, resend throttle, safe generic responses; restrict unverified accounts according to policy. |
| M02-F03 | Form login: Spring Security authentication, BCrypt, account enabled/verified checks, session fixation protection, role-appropriate redirect and safe saved-request handling. |
| M02-F04 | Logout: POST with CSRF; invalidate session and authentication cookies; never use a mutating GET. |
| M02-F05 | Password recovery: non-enumerating request response, expiring hashed single-use reset token, revoke sessions after reset, invalidate used tokens. |
| M02-F06 | Password change: require current password and fresh authentication for sensitive changes; reject weak passwords and notify user. |
| M02-F07 | Login protection: rate limits by account and IP, progressive cooldown, safe error messages, account recovery and audit; avoid permanent attacker-triggered lockout. |
| M02-F08 | Session security: idle/absolute expiry, secure HttpOnly SameSite cookies, list/revoke sessions; enforce account and membership revocation. |
| M02-F09 | MFA (P1): TOTP enrollment after reauthentication, encrypted secret, hashed one-use recovery codes, replay prevention; require for privileged accounts before production. |
| M02-F10 | Development mail: local test mailbox or explicit test adapter; never pretend verification delivery in production if SMTP absent. |

**Working flow:** Register -> verify -> authenticate -> choose authorized workspace/event -> use secure session -> logout/revoke; password recovery uses separate token workflow.

**Acceptance criteria:** Role injection registration fails; duplicate email handled; invalid/expired token denied; wrong password throttled; CSRF required; disabled account cannot use old session; reset token cannot be replayed.

#### M03 — User Profile — ព័ត៌មានផ្ទាល់ខ្លួន

**Priority:** P0  
**Baseline:** Profile read exists; edit and preferences new  
**Authorized actors:** Authenticated user  
**MVC pages/actions:** /profile; /profile/edit; /profile/photo; /profile/preferences; /account/security  
**Persistence:** app_user; user_profile, user_preference, attachment

| Feature ID | Implementation requirement |
|---|---|
| M03-F01 | Profile view/edit: display name, optional Khmer/English names, phone and address; self-service only for own profile. |
| M03-F02 | Email/phone change: verify new address/number before switching; uniqueness and reauthentication; revoke sensitive sessions when needed. |
| M03-F03 | Avatar: validate and resize image; private or explicitly public visibility; replace/remove and authorized serving. |
| M03-F04 | Preferences: locale, timezone, date/number format, notification channel and accessibility options. |
| M03-F05 | Security page: password change, MFA and session links via M02; show last login without exposing other accounts. |
| M03-F06 | Account closure: confirmation, ownership transfer and open-shift check; deactivate or anonymize eligible PII under approved retention policy; preserve financial references. |

**Working flow:** Open own profile -> validate editable fields -> save -> flash confirmation -> render updated session preferences.

**Acceptance criteria:** User cannot edit another profile or role; upload rejects unsafe file; language preference persists; closure does not orphan event or ledger history.

#### M04 — User Management — អ្នកប្រើប្រាស់

**Priority:** P0  
**Baseline:** Directory/create/status actions exist; pagination and lifecycle enhancement  
**Authorized actors:** Admin / Super Admin  
**MVC pages/actions:** /admin/users; /admin/users/new; /admin/users/{id}; /admin/users/{id}/edit; /admin/users/{id}/status  
**Persistence:** app_user; user_status_history, account_invitation

| Feature ID | Implementation requirement |
|---|---|
| M04-F01 | Directory: paginated name/email/role/status search, sorting, registration date and verified indicator; aggregate counts. |
| M04-F02 | Create account: authorized roles only; invitation/temporary setup token, not shared reusable default password; Super Admin creates Admin or Client. |
| M04-F03 | Details and edit: profile fields, eligible role changes via M05, account status and sanitized audit history. |
| M04-F04 | Lifecycle: PENDING, ACTIVE, SUSPENDED, DEACTIVATED; mandatory reason for suspension; session revocation; no hard delete of referenced user. |
| M04-F05 | Protect platform: Admin cannot promote or alter Super Admin/Admin accounts; Super Admin cannot disable self or last privileged account; preserve account history. |
| M04-F06 | Bulk actions: preview eligible client IDs; per-record authorization; reject mixed unauthorized scope; audited execution. |
| M04-F07 | Export: separate permission and sanitized CSV/XLSX, no hashes, secrets or private event financial information. |

**Working flow:** Admin filters users -> opens record -> validates permitted action -> changes state -> revokes access where needed -> audit.

**Acceptance criteria:** Client denied direct admin route; Admin cannot modify protected role; suspended user denied active session; export excludes password hash; paginated data stable.

#### M05 — Roles & Permissions — តួនាទី និងសិទ្ធិ

**Priority:** P0  
**Baseline:** Fixed event/platform role checks exist; custom permission editor P1  
**Authorized actors:** Super Admin / scoped Owner  
**MVC pages/actions:** /admin/roles; /admin/permissions; /workspaces/{id}/roles; event /team/roles  
**Persistence:** role, permission, role_permission, user_role, event_member, workspace_member, membership_role, permission_change

| Feature ID | Implementation requirement |
|---|---|
| M05-F01 | Seed protected built-in platform/workspace/event roles and explicit permission catalog; default deny unknown keys. |
| M05-F02 | Permission resolver: evaluate enabled user, scoped membership, grants, record ownership, target lifecycle and delegation limits; shared service for every controller/service/export. |
| M05-F03 | Role CRUD (P1): create scoped custom roles, description, copy template, edit permissions, deactivate unused role; built-in role restrictions immutable. |
| M05-F04 | Permission matrix (P1): group by module, filter, grant/revoke, preview effective permissions; no wildcards or cross-scope escalation. |
| M05-F05 | Assign roles: event/workspace-specific membership; protected owner transfer; prevent assigning beyond actor authority. |
| M05-F06 | Navigation: server-rendered permission-aware menus and buttons; direct access still denied on server. |
| M05-F07 | Audit and revocation: record old/new grants and actor; invalidate permission cache/session as necessary; display assignment counts. |

**Working flow:** Authorized delegator selects scope -> role -> allowed grants -> validates no escalation -> persists -> access takes effect -> audit.

**Acceptance criteria:** Same user has different roles in two events; cashier cannot access all gifts by URL; reception sees no amounts; custom role cannot grant platform access; self-approval denied even with approval grant.

#### M06 — Workspace & Organization — អង្គភាព

**Priority:** P0  
**Baseline:** New; migrate event-only ownership to tenant hierarchy  
**Authorized actors:** Client, workspace owner/admin  
**MVC pages/actions:** /workspaces; /workspaces/new; /workspaces/{id}; /workspaces/{id}/members; /workspaces/{id}/settings; /workspaces/{id}/switch  
**Persistence:** workspace, workspace_member, workspace_invitation, workspace_setting; wedding.workspace_id

| Feature ID | Implementation requirement |
|---|---|
| M06-F01 | Create personal/family/business workspace: unique ID, name, type, owner, locale/currency defaults; personal workspace provisioned for new account. |
| M06-F02 | Migration: create one personal workspace per existing event owner; attach existing events and appropriate member scopes without broadening access; verify counts and IDs. |
| M06-F03 | Directory and switcher: list only authorized workspaces; clear stale event context when switching; direct requests revalidate membership. |
| M06-F04 | Profile: logo, contact, address and branding; optional business metadata; validated upload. |
| M06-F05 | Invite members: expiring token tied to intended email/workspace; accept/reject/resend/revoke; role assignment explicit, event financial access separate. |
| M06-F06 | Ownership transfer: recipient accepts, current owner reauthenticates; preserve at least one owner; audit change. |
| M06-F07 | Archive/deactivate workspace: no active events or unresolved financial operations; retain history, exports and policy-compliant access. |
| M06-F08 | Workspace analytics: aggregate only events user is authorized to view; multi-event filtering, no leakage by totals. |

**Working flow:** Create workspace -> invite members -> create events -> grant event roles -> switch/operate -> archive when eligible.

**Acceptance criteria:** V1 upgrade retains all gift data; cross-workspace IDs rejected; workspace admin cannot see unrelated wedding gifts; invitation token scoped and single-use.

### B. Event Management

#### M07 — Client Dashboard — ផ្ទាំងគ្រប់គ្រងអតិថិជន

**Priority:** P0  
**Baseline:** Owned/assigned event list exists; dashboard expansion  
**Authorized actors:** Client / event members  
**MVC pages/actions:** /dashboard; /dashboard/calendar; /dashboard/activities  
**Persistence:** wedding, event_member, workspace_member, audit_log, notification (P1)

| Feature ID | Implementation requirement |
|---|---|
| M07-F01 | My events and assigned events: real counts, status, upcoming date, event role, accessible event cards and list toggle. |
| M07-F02 | Quick actions: create event, prepare guests, record gift or review pending action only with permission and event state. |
| M07-F03 | Filters: workspace, event type/status, date range, search; stable pagination and sort; preserve query parameters. |
| M07-F04 | Calendar: day/week/month/year views; event dates and authorized tasks; correct Phnom Penh timezone. |
| M07-F05 | Recent activity: sanitized authorized actions, notifications, upcoming milestones, pending review counts. |
| M07-F06 | Financial overview: confirmed totals only for allowed events; original USD/KHR plus converted estimates with rate label; no public/global private amounts. |
| M07-F07 | Empty state/onboarding: first event walkthrough and help; no fake sample metrics in real account. |

**Working flow:** Sign in -> select workspace -> see authorized events and action cards -> open event/quick action.

**Acceptance criteria:** No event assigned yields meaningful empty state; staff see assigned only; dashboard totals match report and permissions; filters retain context.

#### M08 — Wedding Event Management — កម្មវិធីអាពាហ៍ពិពាហ៍

**Priority:** P0  
**Baseline:** Create/edit/basic lifecycle exist; expanded states and setup needed  
**Authorized actors:** Owner / Manager  
**MVC pages/actions:** /events; /events/new; event /edit; /status; /settings; /duplicate; /cancel  
**Persistence:** wedding, wedding_settings, wedding_status_history, event_sequence

| Feature ID | Implementation requirement |
|---|---|
| M08-F01 | Event wizard: unique event code, name/type, couple names, start/end timestamps, venue/address, optional contact/cover, owner/workspace, expected guests, currency/rate. |
| M08-F02 | Event list and detail: scoped CRUD (archive rather than delete if referenced), search/filter/status and overview tabs. |
| M08-F03 | Edit profile: validate date order, required names/venue, event timezone and state; lock identity-affecting fields when financially posted or preserve snapshots. |
| M08-F04 | Lifecycle actions: DRAFT/PREPARING/READY/ACTIVE/RECONCILING/COMPLETED/ARCHIVED/CANCELLED per global gates; explicit action buttons and blocker messages. |
| M08-F05 | Event settings: accepted currencies, reporting currency, station defaults, locale, receipt format, permissions and readiness dependencies. |
| M08-F06 | Duplicate event: copy eligible settings/groups/templates only; new ID; do not copy guests without explicit selection, tokens, shifts, gifts or ledger. |
| M08-F07 | Cancel/archive: mandatory reason, no unresolved obligations; maintain status history and read-only access. |

**Working flow:** Create draft -> complete preparation/readiness -> activate -> operate -> reconcile -> complete/archive.

**Acceptance criteria:** Invalid date range fails; nonmember blocked; incomplete activation denied; concurrent activate/record safe; duplicate event has zero financial entries; archived mutation denied.

#### M09 — Ceremony Types — ប្រភេទកម្មវិធី

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Super Admin / workspace Owner  
**MVC pages/actions:** /admin/ceremony-types; /workspaces/{id}/ceremony-templates; event /settings  
**Persistence:** ceremony_type, ceremony_template, ceremony_field_definition, ceremony_field_value

| Feature ID | Implementation requirement |
|---|---|
| M09-F01 | Seed wedding, engagement, housewarming, birthday, traditional ceremony and other; Khmer/English labels. |
| M09-F02 | Type CRUD: create/edit/disable code and names; immutable stable code after use; historical labels snapshot. |
| M09-F03 | Templates: required fields, terminology, default groups, relevant optional modules; wedding requires bride/groom, other type host/organizer instead. |
| M09-F04 | Custom fields: typed allowlisted definitions (text/date/number/choice), validation and order; no executable user expressions. |
| M09-F05 | Create event from type; only appropriate screens/labels shown; core gift/currency/ledger rules unchanged. |
| M09-F06 | Reports/filter: ceremony type and date across authorized events; disabled type remains readable in history. |

**Working flow:** Admin publishes type -> owner selects template -> required fields validated -> event uses appropriate labels.

**Acceptance criteria:** Wedding and housewarming both support gifts; nonwedding not forced to add bride/groom; disabled type cannot create new events; existing records still readable.

#### M10 — Bride & Groom — កូនក្រមុំ និងកូនកំលោះ

**Priority:** P0  
**Baseline:** Couple names exist; rich profile P1  
**Authorized actors:** Owner / Manager  
**MVC pages/actions:** event /couple; /couple/save; /couple/gallery  
**Persistence:** wedding; wedding_profile, attachment, gallery_item

| Feature ID | Implementation requirement |
|---|---|
| M10-F01 | Bride/groom Khmer and English names; optional photo, parent names, short story; only consented public fields published. |
| M10-F02 | Couple profile edit with validation, image optimization and safe removal; no mandatory unnecessary sensitive fields. |
| M10-F03 | Family-side settings: BRIDE, GROOM, SHARED; stable classification codes, localized labels and group defaults. |
| M10-F04 | Summary cards: confirmed amounts and attendance by side; shared counted once; classification not legal ownership of money. |
| M10-F05 | Public preview: choose which photos/story fields appear in invitation; private details never auto-published. |

**Working flow:** Enter couple info -> validate -> save -> readiness recalculated -> optional invitation preview.

**Acceptance criteria:** Khmer names render; shared amount not double-counted; private parent/phone info absent from public invitation; report history preserves snapshot.

#### M11 — Event Readiness — ការត្រៀមលក្ខណៈ

**Priority:** P0  
**Baseline:** Basic activation checks exist; full checklist new  
**Authorized actors:** Owner / Manager  
**MVC pages/actions:** event /readiness; /readiness/checks/{id}/complete; /readiness/submit; /activate  
**Persistence:** readiness_check_definition, event_readiness_check, readiness_evidence, wedding_status_history

| Feature ID | Implementation requirement |
|---|---|
| M11-F01 | Checklist: event/profile/date/venue, accepted currency and rate, enabled recording staff, active station, independent reviewer, verification process, backup procedure, optional guest preparation. |
| M11-F02 | Automated checks: derive actual server state, mark critical versus advisory; manual check requires actor/time and optional evidence. |
| M11-F03 | Readiness score: completed applicable checks / applicable checks; exclude N/A; critical gates enforced regardless of score. |
| M11-F04 | Blockers: display missing items and authorized links to resolve; assign responsible user and due date. |
| M11-F05 | Submit READY and activate: transactionally re-evaluate checks, lock event; invalidate READY on critical configuration change. |
| M11-F06 | History: preserve check versions, activation actor and reason; grandfather already-active legacy events safely. |

**Working flow:** Prepare -> complete checks -> evaluate READY -> resolve blockers -> activate.

**Acceptance criteria:** High score with missing reviewer still blocked; disabling station invalidates readiness; event activation races with config change safely.

#### M12 — Event Team — ក្រុមការងារ

**Priority:** P0  
**Baseline:** Existing account assignment/removal; invitations/scheduling P1  
**Authorized actors:** Owner / Manager (view/limited ops)  
**MVC pages/actions:** event /team; /team/add; /team/remove; /team/invitations; /team/schedule  
**Persistence:** event_member, event_invitation, station_assignment, staff_schedule

| Feature ID | Implementation requirement |
|---|---|
| M12-F01 | Team list: display member, event role, active status, station and shift status; searchable/paginated. |
| M12-F02 | Assign existing user by verified email; invite new member with expiring intended-email token; prevent duplicate membership. |
| M12-F03 | Change event role/station: scoped permission and delegation validation; owner immutable except transfer. |
| M12-F04 | Schedule staff: start/end, station, role, optional notes; warn overlap and staffing gaps. |
| M12-F05 | Revoke access: block or safely transfer open shifts/pending custody; historical transactions retain actor; invalidate access promptly. |
| M12-F06 | Staff activity: authorized counts of assigned tasks, shift and recording actions; no ranking by gift value by default. |

**Working flow:** Owner invites -> staff accepts -> owner assigns role/station -> staff operates -> handover/close before removal.

**Acceptance criteria:** Unregistered invite works after account verification; user assigned only to target event; member with open shift cannot be removed silently; direct access after removal denied.

### C. Guest Management

#### M13 — Guest Management — ភ្ញៀវ

**Priority:** P0  
**Baseline:** Add/edit/search/duplicate warning exist; pagination and richer fields needed  
**Authorized actors:** Owner, Manager, Reception, Cashier (limited)  
**MVC pages/actions:** event /guests; /guests/new; /guests/{id}; /guests/save; /guests/{id}/archive  
**Persistence:** guest, guest_group, guest_contact_link, guest_status_history

| Feature ID | Implementation requirement |
|---|---|
| M13-F01 | Guest directory: guest code, Khmer/English name, optional phone/address/company, relation, side, group, invitation count, actual count, invitation status, notes. |
| M13-F02 | Create/edit form: name required, normalized phone if present, nonnegative counts, valid group belonging to event, independent attendance and invitation fields. |
| M13-F03 | Search: name/code/phone (authorized), Khmer Unicode normalization, page/sort/filter by side/group/status; stable results. |
| M13-F04 | Duplicate warning: probable matches by name/phone/side, explicit override with reason; names never unique; optional controlled merge retaining aliases/references. |
| M13-F05 | Walk-in quick add: minimum name and side; optional household/attendee count; no required phone or payment; return to selected recording/check-in form. |
| M13-F06 | Guest detail: authorized profile, invitations, attendance timeline and gifts only if financial permission; cashier own gifts only. |
| M13-F07 | Bulk group/status update: preview, validate per row, atomic or explicit partial result; never mass-delete referenced guests. |
| M13-F08 | Archive/reactivate: retain contribution history and references; separate explicit financial corrections if wrong giver linked. |

**Working flow:** Search -> select existing or create -> duplicate review -> save -> optional check-in/gift.

**Acceptance criteria:** Two same-name people allowed with override; cross-event group rejected; walk-in with no phone/gift succeeds; receptionist receives no amount fields; pagination covers >500 rows.

#### M14 — Guest Groups & Relationships — ក្រុមភ្ញៀវ

**Priority:** P0  
**Baseline:** Custom group create/list exists; relationship and group management expansion  
**Authorized actors:** Owner / Manager / eligible reception  
**MVC pages/actions:** event /groups; /groups/{id}/edit; /groups/{id}/archive; /relationships  
**Persistence:** guest_group, relationship_type, guest_group_member (if multiple tags)

| Feature ID | Implementation requirement |
|---|---|
| M14-F01 | Seed editable categories: family, relatives, friends, university, colleagues, partners, neighbors, VIP, parents' guests, other; localize labels. |
| M14-F02 | Group CRUD: unique normalized name per event, side optional, description, display order; archive rather than orphan references. |
| M14-F03 | Relationships: configurable catalog; assign one relationship and primary reporting group; optional secondary tags. |
| M14-F04 | Assignment: individual or bulk guest selection, move group, validate event scope; preserve historic report labels. |
| M14-F05 | Group summary: invited households/persons, actual attendees and authorized net gifts; avoid double counting if secondary tags used. |

**Working flow:** Create group -> assign guests -> filter directory/report -> archive when unused or migrate membership explicitly.

**Acceptance criteria:** Duplicate group name rejected; archived group cannot be newly assigned; group totals reconcile with event primary-group totals; no cross-event association.

#### M15 — Guest Import & Export — នាំចូល/នាំចេញភ្ញៀវ

**Priority:** P0  
**Baseline:** TSV paste exists; native XLSX/CSV and preview new  
**Authorized actors:** Owner / Manager / explicitly granted staff  
**MVC pages/actions:** event /guests/import; /guests/import/preview; /guests/import/commit; /guests/import/{id}/errors; /guests/export  
**Persistence:** import_job, import_row, export_job, attachment

| Feature ID | Implementation requirement |
|---|---|
| M15-F01 | Download template: XLSX/CSV with column definitions, required name/side and optional phone/group/count; Khmer-compatible UTF-8. |
| M15-F02 | Upload XLSX/CSV or paste TSV: size/row limits, MIME/signature and archive bomb checks, ignore/reject executable formulas, safe parsing with streaming if needed. |
| M15-F03 | Column mapping and preview: normalize fields, identify duplicates within file/database, validate group/side/count; no writes until confirmation. |
| M15-F04 | Commit: actor/event-bound expiring import ID; explicit all-or-nothing default or accepted valid-only mode; idempotent; show created/skipped/error totals. |
| M15-F05 | Error report: row number, safe source values and reasons, downloadable; correct and reimport without duplicating successful rows. |
| M15-F06 | Import history: actor/time/count/status, retain only necessary files per retention policy. |
| M15-F07 | Export: honor filters and permitted columns; CSV injection protection; native XLSX cells typed as text where appropriate; audit sensitive downloads. |

**Working flow:** Download template -> fill -> upload/paste -> preview/resolve duplicates -> commit -> review result.

**Acceptance criteria:** Invalid file/oversize rejected; Khmer data round-trips; stale preview and cross-event import denied; retry creates no duplicate; Excel formulas not executed.

#### M16 — Digital Invitations — ធៀបការឌីជីថល

**Priority:** P1  
**Baseline:** New  
**Authorized actors:** Owner / Manager / token-authorized guest  
**MVC pages/actions:** event /invitations; /invitations/templates; /invitations/edit; /invitations/publish; /invitations/{id}/share; /invite/{token}  
**Persistence:** invitation_template, event_invitation_page, guest_invitation, invitation_token, invitation_view, attachment

| Feature ID | Implementation requirement |
|---|---|
| M16-F01 | Template gallery: bilingual responsive wedding/ceremony layouts; safe editable colors/text/images; no arbitrary script or template execution. |
| M16-F02 | Editor and preview: couple/host name, schedule, venue, story, consented gallery, countdown, optional verified receiving-account instructions. |
| M16-F03 | Publish/version/unpublish: draft preview restricted; explicit public field selection; hide event private data and gift list. |
| M16-F04 | Personal invitation: high-entropy token, store hash, scoped guest/event/version, expiry/revocation; avoid guessable guest IDs and token logs. |
| M16-F05 | QR: encode invitation URL or separate single-purpose check-in token; do not encode gift amounts or sensitive data. |
| M16-F06 | Distribution: copy link, download printable card, opt-in sharing/email/Telegram integration when configured; track delivery status truthfully. |
| M16-F07 | Tracking: invited/sent/seen/responded metadata; privacy-conscious aggregated views; invitations editable/revocable. |

**Working flow:** Choose template -> customize -> preview -> publish -> create guest tokens -> distribute -> guest opens own invitation/RSVP.

**Acceptance criteria:** Revoked token denied; another guest cannot be enumerated; draft not public; unsafe editor text escaped; QR maps to correct event; no private gift totals.

#### M17 — RSVP — បញ្ជាក់វត្តមាន

**Priority:** P1  
**Baseline:** New  
**Authorized actors:** Guest token / Owner / Reception  
**MVC pages/actions:** /invite/{token}/rsvp; event /rsvp; /rsvp/{id}/update; /rsvp/remind  
**Persistence:** rsvp_response, rsvp_history, guest_invitation

| Feature ID | Implementation requirement |
|---|---|
| M17-F01 | Guest accepts/declines, confirms attendee count within configured limit, optional minimal dietary/accessibility note; no gift required. |
| M17-F02 | Deadline and state: PENDING/ACCEPTED/DECLINED/CANCELLED; allow changes until deadline, authorized override audited. |
| M17-F03 | Single current response per invitation; preserve response history; use token and CSRF protection, idempotent submit. |
| M17-F04 | Staff dashboard: filter statuses, party counts, response rates and deadlines; distinguish invitations versus people. |
| M17-F05 | Manual response entry with actor/source; reminder preview and opt-in delivery status via notifications. |
| M17-F06 | Sync invited/expected count policy explicitly; RSVP never creates attendance or payment. |

**Working flow:** Guest opens invitation -> submits response -> sees confirmation -> staff reviews response and plans seating.

**Acceptance criteria:** Expired/revoked token cannot respond; duplicate submit updates same response safely; declined guest can still walk in; no gift or check-in created by RSVP.

#### M18 — Attendance & Check-in — វត្តមានភ្ញៀវ

**Priority:** P0  
**Baseline:** Manual actual count exists; QR/history P1  
**Authorized actors:** Reception, Cashier, Manager, Owner  
**MVC pages/actions:** event /attendance; /guests/check-in; /attendance/scan; /attendance/{id}/correct  
**Persistence:** guest_attendance, attendance_history, checkin_token; guest.attended projection

| Feature ID | Implementation requirement |
|---|---|
| M18-F01 | Reception screen: quick search, name/side/group and invited/actual count; no financial fields; keyboard/mobile friendly. |
| M18-F02 | Manual check-in: set or increment actual count using explicit operation; capture actor/time; warn over-invitation rather than auto-reject legitimate attendees. |
| M18-F03 | Walk-in check-in: create minimal guest then record actual people atomically or clearly handle partial failure. |
| M18-F04 | QR scan (P1): verify event-scoped token, show guest identity, confirm count; no blind duplicate increments; manual fallback. |
| M18-F05 | Duplicate prevention: idempotency key, current check-in display, optimistic locking/version check; correction authorized with reason. |
| M18-F06 | Live attendance: invited people, actual people, guest records and attendance rate; zero denominator => N/A; walk-ins may yield >100%. |
| M18-F07 | Attendance log/export: date, staff, group and side filters; restrict sensitive notes. |

**Working flow:** Guest arrives -> search/scan -> confirm headcount -> save attendance -> direct to seating/gift desk independently.

**Acceptance criteria:** Repeated scan does not increment twice; two receptions avoid lost updates; no gift needed; gift from absent guest accepted; count corrections audited.

#### M19 — Seating & Tables — តុភ្ញៀវ

**Priority:** P1  
**Baseline:** New  
**Authorized actors:** Owner / Manager / Reception  
**MVC pages/actions:** event /seating; /tables; /tables/{id}/edit; /seating/assign; /seating/move; /seating/print  
**Persistence:** seating_table, seat_assignment, seating_layout

| Feature ID | Implementation requirement |
|---|---|
| M19-F01 | Table CRUD: unique number/name, capacity, side/VIP/zone, coordinates optional; deactivate only after resolving assignments. |
| M19-F02 | Visual floor plan: responsive table cards/grid; accessible list alternative; drag/drop optional with server-confirmed save and keyboard move action. |
| M19-F03 | Assign guest/household or party subset, seat count, table capacity; transactional capacity lock to prevent overselling seats. |
| M19-F04 | Move/unassign: confirm target capacity, update atomically; handle guest count changes with warning/review. |
| M19-F05 | Reception lookup: guest/table number, occupancy, unassigned list; no gift values. |
| M19-F06 | Print/export: table plan, guest/table directory, remaining seats, count by group. |

**Working flow:** Create tables -> assign expected/RSVP parties -> review capacity -> reception locates table -> adjust authorized changes.

**Acceptance criteria:** Concurrent assignments cannot exceed capacity; moving guest frees old seats; cross-event table rejected; deleting occupied table blocked.

### D. Gift Management

#### M20 — Gift Recording — កត់ចំណងដៃ

**Priority:** P0  
**Baseline:** Mixed currency cash/digital/item and UUID exist; harden workflow  
**Authorized actors:** Owner / Manager / Cashier  
**MVC pages/actions:** event /record; /gifts/new; /gifts/{id}; /record (POST); /record/retry  
**Persistence:** gift, payment, gift_item, ledger_entry, cash_movement, idempotency_request

| Feature ID | Implementation requirement |
|---|---|
| M20-F01 | Fast cashier form: selected guest or walk-in, Khmer giver name, side, optional note; preserve guest/side snapshot and event code/receipt number. |
| M20-F02 | Monetary lines: cash USD/KHR, bank/QR USD/KHR; allow repeated legitimate gifts, multiple lines and methods; positive validated amount for entered line. |
| M20-F03 | Nonmonetary gift: item description/category/count, no invented cash equivalent; require at least one valid item or payment. |
| M20-F04 | Digital reference: receiving account, provider reference, optional private evidence; duplicate check and pending verification; multiple partial lines supported. |
| M20-F05 | Cash confirmation: actual received amounts, active authorized station/shift, server-side FX snapshot; no cash confirmation without shift. |
| M20-F06 | Summary preview: original totals, confirmed cash versus pending digital, converted estimate; server recomputes all amounts, never trust hidden totals. |
| M20-F07 | Transactional save: validate permission/state, idempotency payload hash, payment uniqueness, post ledger/cash/audit atomically; safe retry after network failure. |
| M20-F08 | Save and next: large controls, focus guest field, print optional acknowledgment, show clear success only after commit; keep form errors/values. |
| M20-F09 | Own history: cashier only own authorized records; corrections/refunds via M34, no destructive edit/delete of confirmed record. |

**Working flow:** Search/register guest -> enter lines/items -> preview/count cash -> submit -> confirmed cash/pending digital -> receipt -> next guest.

**Acceptance criteria:** USD50+KHR100000 at rate4000 totals USD75; pending digital excluded; no open shift blocked; same request concurrent creates one gift; changed payload same key conflict; rollback leaves no orphan ledger.

#### M21 — Digital Gift Book — សៀវភៅចំណងដៃ

**Priority:** P0  
**Baseline:** List/detail/name-side filter exist; full queries and exports needed  
**Authorized actors:** Owner / Manager / Finance / authorized Viewer / Cashier own  
**MVC pages/actions:** event /gifts; /gifts/{id}; /gifts/print; /gifts/export  
**Persistence:** gift, payment, ledger_entry, gift_item, adjustment, receipt

| Feature ID | Implementation requirement |
|---|---|
| M21-F01 | Directory: code, giver, side/group snapshot, date, confirmed USD/KHR, pending amount/count, method, effective status, cashier/station. |
| M21-F02 | Search/filter/sort/pagination: name/code/date/side/group/station/cashier/currency/method/status; allowlisted sort columns; stable pagination. |
| M21-F03 | Detail: original payment amounts, rate snapshot, verification and ledger entries, item list, correction/refund/receipt history, actor and timestamp. |
| M21-F04 | Summary: aggregate entire filtered result (not page only); confirmed net originals, pending/rejected separately, converted estimate using snapshots. |
| M21-F05 | Print and export: traditional gift book layout, Khmer-compatible fonts, authorized fields; same filters and totals as screen. |
| M21-F06 | Record actions: eligible correction/refund requests; no direct destructive changes; archive remains readable. |

**Working flow:** Filter gift book -> review detail -> optional request correction -> export/print with consistent totals.

**Acceptance criteria:** Own-only cashier cannot view others by direct URL/export; report total matches ledger despite pagination; partial refund shown correctly; no double count for mixed lines.

#### M22 — Non-monetary Gifts — ចំណងដៃជាវត្ថុ

**Priority:** P0  
**Baseline:** Free-text item exists; structured inventory P1  
**Authorized actors:** Cashier / Owner / Manager  
**MVC pages/actions:** event /gift-items; /gift-items/{id}; /gift-items/{id}/handover; /gift-items/categories  
**Persistence:** gift_item, gift_item_category, item_custody_movement, attachment

| Feature ID | Implementation requirement |
|---|---|
| M22-F01 | Record item with category, description, quantity, unit, giver/event and received timestamp; optional private photo. |
| M22-F02 | Category CRUD: gold/jewelry/household/other, localized labels and unit rules; disable unused category safely. |
| M22-F03 | Optional valuation (P1): amount/currency/date/source, clearly estimate only; not ledger income or cash balance. |
| M22-F04 | Inventory list: item status RECEIVED/TRANSFERRED/RETURNED, custodian/location, filter/group summaries. |
| M22-F05 | Handover/return (P1): receiver acknowledgment, quantity validation, reason, audit and versioned custody history; no monetary posting. |
| M22-F06 | Correction: preserve original item entry; authorized adjustment of quantity/description with history; prevent negative inventory. |

**Working flow:** Record item -> confirm custody -> list inventory -> optional handover/return -> audit.

**Acceptance criteria:** Item-only gift valid; zero quantity rejected; no money total affected; return cannot exceed received quantity; unauthorized photo access denied.

#### M23 — Gift Receipts — បង្កាន់ដៃ

**Priority:** P0  
**Baseline:** Printable acknowledgment exists; versioned receipt/PDF P1  
**Authorized actors:** Cashier own / Owner / Finance / eligible guest link  
**MVC pages/actions:** event /gifts/{gift}/receipt; /receipts/{id}; /receipts/{id}/print; /receipts/{id}/download  
**Persistence:** receipt, receipt_version, receipt_share_token, attachment

| Feature ID | Implementation requirement |
|---|---|
| M23-F01 | Generate unique event-scoped receipt number on confirmed contribution; snapshot giver, original confirmed amounts, item details, date/station/cashier. |
| M23-F02 | Pending acknowledgment: clearly separate unverified amounts and exclude from confirmed receipt; issue updated version after confirmation. |
| M23-F03 | Bilingual template: brand/couple/event, gratitude message, USD/KHR, optional rate label; print A4/A5/thermal widths. |
| M23-F04 | Reprint/download: same receipt version, no new gift/ledger entry; private PDF with Khmer-capable font embedding. |
| M23-F05 | Corrections/refunds: issue superseding receipt version referencing original; old copy visibly superseded but preserved. |
| M23-F06 | Optional guest share (P1): scoped expiring/revocable token, only own receipt, no other guest information; audit issue/revoke. |

**Working flow:** Confirm gift -> generate acknowledgment -> print/download -> reprint same version or supersede after adjustment.

**Acceptance criteria:** Receipt total matches ledger at version time; pending labeled; reprint no duplicate; old version preserved; guest link cannot view other receipt.

#### M24 — Historical Gift Management — ប្រវត្តិចំណងដៃ

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Workspace Owner / explicitly permitted family member  
**MVC pages/actions:** /workspaces/{id}/contacts; /contacts/{id}/history; /history/import; /history/reports  
**Persistence:** family_contact, contact_alias, guest_contact_link, historical_gift_record, historical_import

| Feature ID | Implementation requirement |
|---|---|
| M24-F01 | Private contact directory: Khmer/English name, phone optional, relationship, aliases and notes; workspace-scoped identity distinct from event guest. |
| M24-F02 | Link existing guests to contact manually or via reviewed suggestions; no automatic merge on name/phone alone. |
| M24-F03 | History timeline: completed incoming gifts and outgoing records, ceremony/date/original currency, source and permission check per event. |
| M24-F04 | Import old paper book: manual or CSV/XLSX, provenance, date, amounts/currency and source note; label historical/unverified; never add to active event ledger. |
| M24-F05 | Contact merge/split: authorized review, preserve aliases and links; detect conflicts; audit and reversible mapping. |
| M24-F06 | Search/report: date range, contact, event/ceremony and incoming/outgoing originals; optional historical conversion labeled separately. |
| M24-F07 | Privacy controls: contacts and private notes visible only to explicitly granted family workspace members; no cross-workspace search. |

**Working flow:** Create contact -> link historic event guests or import old records -> review timeline -> use as voluntary reference.

**Acceptance criteria:** Imported old gift does not change active event money; same-name contacts remain separate; unauthorized workspace history denied; outgoing record not a debt.

#### M25 — Outgoing Gifts — ចំណងដៃដែលបានចូលរួម

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Workspace Owner / authorized family member  
**MVC pages/actions:** /workspaces/{id}/outgoing-gifts; /new; /{id}/edit; /{id}/archive  
**Persistence:** outgoing_gift, outgoing_gift_payment, family_contact, reminder

| Feature ID | Implementation requirement |
|---|---|
| M25-F01 | Record gifts voluntarily given to another person: contact, event type/name/date, original USD/KHR lines, method and notes. |
| M25-F02 | Upcoming ceremony reminder: user-configured date, opt-in notifications, no auto-payment or compulsory amount suggestion. |
| M25-F03 | History reference: display previous gifts received from contact with provenance and dates, not required repayment. |
| M25-F04 | Edit/correct/archive own record with reason, version history; prevent negative new amounts; historical entry distinct from incoming event ledger. |
| M25-F05 | Search/filter/export: by person, event type/year, currency and method; independent incoming/outgoing totals. |
| M25-F06 | Privacy: restrict family financial history; no public guest comparison or messaging about contribution amounts. |

**Working flow:** Select contact -> record outgoing gift -> save -> update private history/report.

**Acceptance criteria:** Outgoing amount not deducted from active wedding gifts; history remains private; mixed currencies preserved; edit retains audit trail.

### E. Financial Management

#### M26 — Payment Management — ការទូទាត់ប្រាក់

**Priority:** P0  
**Baseline:** Cash/digital pending and verification exist; richer evidence and status  
**Authorized actors:** Finance / Manager / Owner; Cashier records  
**MVC pages/actions:** event /payments; /payments/{id}; /payments/verify; /payments/{id}/reject; /payments/{id}/evidence  
**Persistence:** payment, payment_verification, payment_evidence, payment_reference, ledger_entry

| Feature ID | Implementation requirement |
|---|---|
| M26-F01 | Payment directory: gift reference, method, currency, original amount, receiving account, reference, effective status, recorder/time; filters and pagination. |
| M26-F02 | Cash receipt: confirmed only after actual receipt in open shift; digital verification queue independent of cashier shift. |
| M26-F03 | Bank/QR verification: match receiving account, amount, currency, transaction reference and actual receipt; require verifier identity and reason; screenshots supplementary only. |
| M26-F04 | Reject invalid/duplicate transfer with reason; retain original record and evidence; correction creates new eligible line rather than overwriting confirmed history. |
| M26-F05 | Mixed/partial payments: derive gift status from individual confirmed/pending/rejected lines; payment method summary derived from ledger. |
| M26-F06 | Evidence upload: private authorized file, type/size checks and retention; redact unnecessary bank details; do not log attachment tokens. |
| M26-F07 | Verification concurrency: lock target, pending-only transition, one receipt posting, unique provider reference; idempotent repeat action. |
| M26-F08 | Refund link: use M34; preserve original payment and show net/refund history; reconciliation and report consistency. |

**Working flow:** Record digital pending -> finance matches actual bank receipt -> approve/reject -> append confirmed posting only on success -> update gift status/report.

**Acceptance criteria:** Pending transfer excluded; same reference concurrent confirmation once; unauthorized verifier denied; rejected line not income; mixed cash/digital partial state correct.

#### M27 — Currencies & Exchange Rates — រូបិយប័ណ្ណ

**Priority:** P0  
**Baseline:** USD/KHR precision and snapshots exist; rate history/settings expansion  
**Authorized actors:** Owner / Manager with currency permission  
**MVC pages/actions:** event /currencies; /exchange-rates; /exchange-rates/new; /exchange-rates/{id}  
**Persistence:** currency, exchange_rate, wedding_settings, payment.fx_rate, ledger_entry.rate_snapshot (actual schema names may differ)

| Feature ID | Implementation requirement |
|---|---|
| M27-F01 | Master currencies: stable ISO codes USD/KHR, symbols, decimal scales, active status; no disabling currency with pending operations. |
| M27-F02 | Configure accepted currencies and base reporting currency per event; require valid accounting rate for conversion. |
| M27-F03 | Exchange rate CRUD: positive KHR per USD, effective date/time, source note and creator; append version rather than overwrite used rates. |
| M27-F04 | Conversion preview: original totals and labeled estimates both directions; server calculates with BigDecimal and consistent rounding policy. |
| M27-F05 | Snapshot: immutable applicable rate on each confirmed/draft payment according to documented recording policy; reversal uses original rate. |
| M27-F06 | History/report: effective rates, original and converted amounts, filter by event/date; optional what-if conversion clearly separate from accounting history. |

**Working flow:** Configure currencies -> publish accounting rate -> record gift using snapshot -> update rate for future gifts -> retain prior report values.

**Acceptance criteria:** Zero/negative rate, USD excess decimals and fractional KHR rejected; rate update doesn't change existing gift USD equivalent; sum-then-round consistent.

#### M28 — Financial Ledger — បញ្ជីហិរញ្ញវត្ថុ

**Priority:** P0  
**Baseline:** Append-only signed ledger and constraints exist; refactor source traceability  
**Authorized actors:** Finance / Owner / Manager read; service-only posting  
**MVC pages/actions:** event /ledger; /ledger/{id}; /ledger/export  
**Persistence:** ledger_entry, payment, adjustment, ledger_source, financial_period_snapshot

| Feature ID | Implementation requirement |
|---|---|
| M28-F01 | Posting service: append receipt/reversal/correction/refund signed entries with event/workspace, payment/gift reference, currency, original rate, source type/id, actor and timestamp. |
| M28-F02 | Unique source posting key; DB append-only enforcement and restricted runtime privileges; no public CRUD for posted entries. |
| M28-F03 | Read directory: filter by date, type, currency, station/cashier, source/gift; inspect linked document and adjustment history. |
| M28-F04 | Financial summary: confirmed net per currency, converted using entry rate snapshots; separate pending, noncash, custody and expense data. |
| M28-F05 | Consistency checks: compare payment net, adjustment execution, ledger source, cash movement and report totals; exception report without silently rewriting records. |
| M28-F06 | Final snapshots: reporting version, cutoff, source record references/hash, approver; immutable totals and documented rounding. |
| M28-F07 | Recovery: authorized compensating transactions with reason and independent approval; never direct UPDATE/DELETE confirmed ledger. |

**Working flow:** Business action validates -> service posts ledger and linked custody/audit in transaction -> reports read postings -> reconcile -> snapshot.

**Acceptance criteria:** Duplicate posting prevented; direct ledger mutation rejected by DB; refund/correction signs correct; cash handover not income; failed transaction leaves no partial posting.

#### M29 — Bank Account & KHQR — គណនីធនាគារ និង KHQR

**Priority:** P1 manual / P3 provider  
**Baseline:** New; baseline manual digital reference only  
**Authorized actors:** Owner / Finance / authorized guest instruction view  
**MVC pages/actions:** event /bank-accounts; /bank-accounts/{id}/edit; /bank-accounts/{id}/qr; /bank-reconciliation; /bank-integrations  
**Persistence:** bank_account, payment_qr, bank_statement_import, bank_transaction, bank_match, provider_configuration, provider_event

| Feature ID | Implementation requirement |
|---|---|
| M29-F01 | Receiving accounts: authorized owner, bank name, masked account identifier, currency, verification status, active flag; private full details encrypted where necessary. |
| M29-F02 | Static QR upload/display: validate image and intended receiving account, owner confirms destination and explicit publication; never claim a payment is made by scanning. |
| M29-F03 | Manual verification/reconciliation: import or enter bank statement references, match amount/currency/account, detect duplicates and unmatched rows; only verified actual receipt posts. |
| M29-F04 | Bank report: recorded pending/confirmed, bank matched/unmatched, discrepancy and reviewer; authorized exports with masked identifiers. |
| M29-F05 | Provider adapter (P3): configure real approved bank/KHQR integration from provider documentation, secrets via environment/secret store; feature flag disabled by default. |
| M29-F06 | Dynamic QR and status (P3): create provider-authorized request if supported; bind event/payment, verify actual amount/currency/account, expiration and status; no platform custody. |
| M29-F07 | Authenticated callback/polling (P3): verify provider signature/authentication, prevent replay, unique event ID, durable retries and reconciliation; no trust of browser redirect or QR screenshot. |
| M29-F08 | Integration health and fallback: surface configuration/connection errors, retain manual verification; do not invent endpoints, credentials or pretend real confirmation. |

**Working flow:** Owner configures receiving account -> guest/staff uses valid instructions -> actual bank receipt matched -> authorized verification -> ledger posts once.

**Acceptance criteria:** Wrong currency/account/reference cannot match; static QR doesn't confirm payment; replay callback once; absent credentials means integration unavailable not successful; no guest access to full bank statement.

#### M30 — Recording Stations — កន្លែងកត់ចំណងដៃ

**Priority:** P0  
**Baseline:** Station creation/list and uniqueness exist; station CRUD/assignments  
**Authorized actors:** Owner / Manager  
**MVC pages/actions:** event /stations; /stations/{id}; /stations/{id}/edit; /stations/{id}/assign; /stations/{id}/status  
**Persistence:** station, station_assignment, cashier_shift

| Feature ID | Implementation requirement |
|---|---|
| M30-F01 | Create station: unique event code/name, location label, bride/groom/shared classification optional, enabled flag. |
| M30-F02 | Directory/detail: assigned users, current shift state, authorized station totals and status. |
| M30-F03 | Edit/disable: cannot deactivate station with active/review shift or unresolved transfer; preserve historic name/code snapshot. |
| M30-F04 | Assign cashier: eligible event member and schedule; explicit shift ownership; no shared credential. |
| M30-F05 | Station restrictions: one active/review shift per station; validate event and staff assignment when opening; configurable permitted methods if needed. |
| M30-F06 | Station summary: confirmed gift amounts by station, expected cash by active shift, pending counts; avoid duplicating transfers. |

**Working flow:** Create stations -> assign cashiers -> open shift -> record gifts -> close -> archive station if eligible.

**Acceptance criteria:** Concurrent opening same station yields one shift; cross-event station blocked; inactive station can't open; station totals reconcile with ledger.

#### M31 — Cashier Shifts — វេនអ្នកកត់ចំណងដៃ

**Priority:** P0  
**Baseline:** Open/close, count and variance review exist; richer history and custody  
**Authorized actors:** Cashier / authorized owner or manager / finance review  
**MVC pages/actions:** event /cash; /cash/open; /cash/close; /shifts/{id}; /shifts/{id}/count; /shifts/{id}/history  
**Persistence:** cashier_shift, shift_opening_balance, cash_movement, cash_count, cash_reconciliation

| Feature ID | Implementation requirement |
|---|---|
| M31-F01 | Open shift: choose authorized active station, enter USD/KHR opening balances and source/custodian; enforce one active/review shift per station/cashier. |
| M31-F02 | Shift dashboard: opened time, cashier, station, original gift receipts, expected cash, handovers, pending adjustments and counts; own-only cashier scope. |
| M31-F03 | Cash operation validation: event ACTIVE for receipts, open shift, sufficient available amount for physical outflow; lock shift and event. |
| M31-F04 | Submit cash count: amounts/denominations, timestamp, explanation for variance; freeze new cash recording while reviewing. |
| M31-F05 | Close shift: zero variance auto-close only if no pending operations; discrepancy independent review; preserve closure record/custody destination. |
| M31-F06 | Shift history: open/review/closed, counts and revisions, actor, custody, filters and printable report. |
| M31-F07 | Abandoned shift recovery: authorized manager transfer/reassignment or controlled close with evidence and independent approval; never silently delete shift. |

**Working flow:** Open -> receive/correct/handover -> count -> review if variance -> close -> transfer remaining custody or track retained cash.

**Acceptance criteria:** Cash without shift blocked; same cashier/station duplicate opening prevented; pending handover blocks close; old shift not editable; opening cash not gifts.

#### M32 — Cash Handover — ការប្រគល់សាច់ប្រាក់

**Priority:** P0  
**Baseline:** External custodian request/review exists; full custody transfer enhancement  
**Authorized actors:** Cashier sender / receiver / Finance reviewer  
**MVC pages/actions:** event /cash/handover; /handovers; /handovers/{id}/confirm; /handovers/{id}/review; /custody  
**Persistence:** handover, cash_custody_account, custody_transfer, cash_movement, approval_request

| Feature ID | Implementation requirement |
|---|---|
| M32-F01 | Request transfer: source shift/custody, destination authorized internal or external custodian, currency, positive amount, reason and request key. |
| M32-F02 | Available balance: reserve pending amount, reject overcommit/insufficient cash, lock source and destination consistently. |
| M32-F03 | Receiver acknowledgment: named actor confirms actual physical receipt and currency; external receiver identity documented and independently reviewed. |
| M32-F04 | Approval/rejection: independent reviewer, sender cannot approve own transfer; canceled/rejected releases reservation and posts nothing. |
| M32-F05 | Posting: atomically linked debit/credit for internal transfer, external departure and acknowledgment; no gift income change; immutable movement references. |
| M32-F06 | Transfer list/detail: pending/confirmed/rejected/cancelled, source/destination, reference, times, receipt and audit. |
| M32-F07 | Central custody summary: balance per currency/custodian, retained cash from closed shifts, movement reconciliation; prevent double count opening transfers. |

**Working flow:** Request -> reserve -> physically deliver -> receiver confirms -> independent review if needed -> post both sides -> release reservation.

**Acceptance criteria:** Transfer USD500 reduces source and increases internal destination by USD500, total gift unchanged; duplicate confirm once; concurrent transfers don't exceed available; rejection posts nothing.

#### M33 — Cash Reconciliation — ផ្ទៀងផ្ទាត់សាច់ប្រាក់

**Priority:** P0  
**Baseline:** Expected/actual and variance review exist; versioned count/rejection/central custody  
**Authorized actors:** Cashier count / Finance reviewer / Owner  
**MVC pages/actions:** event /reconciliation; /cash/variance/review; /reconciliation/{id}/recount; /reconciliation/{id}/approve; /reconciliation/report  
**Persistence:** cash_count, cash_count_detail, cash_reconciliation, cash_reconciliation_version, variance_decision, cash_movement

| Feature ID | Implementation requirement |
|---|---|
| M33-F01 | Expected cash calculation per original currency from opening and signed cash movements; pending transactions shown separately, no bank amount included. |
| M33-F02 | Physical count: enter total or banknote denominations (USD/KHR), validate nonnegative values and arithmetic; retain entered count snapshot. |
| M33-F03 | Variance: actual minus expected, shortage/overage classification, reason and optional evidence; exact by currency, not converted netting. |
| M33-F04 | Submit and freeze: lock shift, prevent pending cash operations, snapshot expected/actual/cutoff, mark REVIEW if discrepancy. |
| M33-F05 | Review: independent approval or reject/request recount; preserve previous version; no fake gift adjustment to force balance. |
| M33-F06 | Close and central reconciliation: confirm closing custody and cash handovers, reconcile event-level physical cash across accounts. |
| M33-F07 | Reports: shift, station, custody and event totals, variance explanation and approval version, printable/audited export. |

**Working flow:** Calculate expected -> count -> compare -> recount or independent review -> approve -> close -> final event reconciliation.

**Acceptance criteria:** Opening100+receipts2000−handover500−refund50=1550; actual1540 gives shortage10; USD shortage not offset by KHR overage; approved variance not gift income.

#### M34 — Corrections & Refunds — កែតម្រូវ និងបង្វិលប្រាក់

**Priority:** P0  
**Baseline:** Signed adjustment/refund requests exist; split execution from approval  
**Authorized actors:** Cashier own / Owner / Manager / Finance independent review  
**MVC pages/actions:** event /adjustments/request; /adjustments/review; /adjustments/{id}; /refunds/{id}/execute; /gifts/{id}/corrections  
**Persistence:** adjustment, adjustment_version, refund_execution, approval_request, ledger_entry, cash_movement

| Feature ID | Implementation requirement |
|---|---|
| M34-F01 | Correction request: original payment/gift, kind RECORDING_CORRECTION/VOID/REFUND/METADATA, proposed change, magnitude, reason, evidence and target version. |
| M34-F02 | Validate balance: receipt correction uses signed delta or linked reversal/replacement; refund reserves remaining amount and never over-refunds; no negative net confirmed payment. |
| M34-F03 | Metadata correction: giver/side/group changes preserve original snapshot and require appropriate review; use versioned reporting projection, no ledger amount mutation. |
| M34-F04 | Independent approval: reviewer cannot be requester, verify target hasn't changed; approve/reject/revise/cancel with mandatory decision reason. |
| M34-F05 | Recording correction posts delta and adjusts expected cash for original open shift, not an actual cash return; post-close changes require M43 amendment. |
| M34-F06 | Refund execution: approval authorizes payment; custodian confirms actual returned cash from open authorized shift or finance verifies real digital refund reference; idempotent posting once. |
| M34-F07 | History: original and proposed values, request/version, approval, execution and linked postings; effective gift status and superseding receipt. |
| M34-F08 | Failure/cancellation: release reservation only if money not returned; preserve evidence and flag ambiguous external execution for reconciliation. |

**Working flow:** Request -> validate/reserve -> independent review -> correction posts immediately or refund awaits actual execution -> ledger/cash/receipt/audit updated.

**Acceptance criteria:** 100 recorded then decrease50 => net50 without physical refund; actual refund20 => net30; self-approve fails; concurrent refunds <= balance; approved but unexecuted refund not posted.

### F. Wedding Planning

#### M35 — Budget — ថវិកា

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Owner / Manager / Finance  
**MVC pages/actions:** event /budget; /budget/categories; /budget/revisions; /budget/approve  
**Persistence:** budget, budget_category, budget_line, budget_version, budget_revision

| Feature ID | Implementation requirement |
|---|---|
| M35-F01 | Create budget with base reporting currency and original USD/KHR allocations; categories venue, catering, decoration, clothes, makeup, media, music, invitations, transport, other. |
| M35-F02 | Allocate planned amounts by category, notes and effective period; positive values, totals automatically calculated. |
| M35-F03 | Submit/approve version; revised budget has reason and independent review; preserve prior approved versions. |
| M35-F04 | Track commitments, approved expenses and actual paid separately; remaining allocation and utilization; zero budget displays N/A for percentage. |
| M35-F05 | Warnings for over-budget categories; configurable block or require exception approval, not silent negative balances. |
| M35-F06 | Dashboard/export: planned vs committed vs paid and gift income comparison separately; use documented conversion rates. |

**Working flow:** Draft budget -> allocate -> approve -> monitor approved/paid expenses -> revise with reason -> final budget report.

**Acceptance criteria:** Unpaid invoice not actual expense payment; revision preserves prior budget; over-budget policy enforced; no budget entry changes gift ledger.

#### M36 — Expenses — ចំណាយ

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Owner / Manager / Finance  
**MVC pages/actions:** event /expenses; /expenses/new; /expenses/{id}; /expenses/{id}/submit; /expenses/{id}/payments  
**Persistence:** expense, expense_category, expense_invoice, expense_payment, expense_ledger, expense_adjustment

| Feature ID | Implementation requirement |
|---|---|
| M36-F01 | Expense form: category, supplier, description, invoice/reference, original currency/amount, date, due date and private attachments. |
| M36-F02 | Lifecycle: DRAFT, PENDING_APPROVAL, APPROVED, REJECTED, PARTIALLY_PAID, PAID, CANCELLED; paid status derived from confirmed payment records. |
| M36-F03 | Approval: compare budget and commitments, independent review, exception reasons; approved expense not automatically paid. |
| M36-F04 | Record actual payments: partial/full, method, currency and verified reference; prevent overpayment; linked custody outflow only if explicitly paid from event cash with permission. |
| M36-F05 | Corrections/refunds: append expense ledger adjustment, retain invoice and actual payment history; no changes to gift ledger. |
| M36-F06 | Search/filter/export: supplier, date/category, status, paid/unpaid balances, original currency and converted totals. |
| M36-F07 | Financial summary: net gifts less actual paid expenses labeled as such, not total family wealth; distinguish obligations and actual outflows. |

**Working flow:** Create invoice -> submit -> approve -> record actual payment(s) -> reconcile -> report.

**Acceptance criteria:** Approve expense doesn't reduce cash; partial payment status correct; duplicate bank reference blocked; linked physical payment reduces custody once and not gift income.

#### M37 — Vendors & Suppliers — អ្នកផ្គត់ផ្គង់

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Owner / Manager / Finance  
**MVC pages/actions:** event /vendors; /vendors/{id}; /vendors/{id}/quotes; /vendors/{id}/contracts; /vendors/{id}/deliveries  
**Persistence:** vendor, vendor_category, vendor_quote, vendor_contract, vendor_milestone, vendor_evaluation

| Feature ID | Implementation requirement |
|---|---|
| M37-F01 | Vendor directory: service category, business name, contact details, address, optional notes; workspace reuse with explicit event association. |
| M37-F02 | Service categories: catering, venue, decoration, photography/video, clothing, makeup, music, transport; configurable. |
| M37-F03 | Quotation comparison: price/currency, scope, dates, validity, terms and attachments; choose supplier with documented reason. |
| M37-F04 | Contract and deliverables: signed document metadata, amount, deposit and milestones; private files and access control. |
| M37-F05 | Payment links: use M36 for deposits and payments; derive outstanding balance, avoid duplicate expense accounting. |
| M37-F06 | Delivery acceptance: status and evidence, responsible staff, private evaluation; no public review unless explicitly published. |
| M37-F07 | Reports: vendor commitments/paid balances, upcoming due dates and service completion. |

**Working flow:** Register vendor -> compare quotes -> approve contract -> track deliveries -> record actual payments via expenses -> close.

**Acceptance criteria:** Deposit and final payment sum to vendor paid total once; unauthorized contract download denied; cancelled contract retained; vendor history scoped.

#### M38 — Wedding Timeline & Tasks — ផែនការ និងភារកិច្ច

**Priority:** P2  
**Baseline:** New  
**Authorized actors:** Owner / Manager / assigned team member  
**MVC pages/actions:** event /timeline; /tasks; /tasks/{id}; /tasks/{id}/status; /calendar  
**Persistence:** milestone, task, task_assignment, task_dependency, task_comment, task_attachment, task_status_history

| Feature ID | Implementation requirement |
|---|---|
| M38-F01 | Milestone CRUD: name, dates, owner, dependencies, completion rules; preparation stages and ceremony schedule. |
| M38-F02 | Task CRUD: title, description, priority, assignee, due/start, milestone, checklist and evidence; authorized edits only. |
| M38-F03 | Kanban: TO_DO, IN_PROGRESS, DONE, optional BLOCKED; server validates state transitions; keyboard alternative to drag/drop. |
| M38-F04 | Dependencies: no cyclic dependencies; warn/block completion based on configured prerequisite; milestone progress derived from task statuses. |
| M38-F05 | Calendar/timeline: day/week/month, event timezone, deadline filters and overdue indicators. |
| M38-F06 | Collaboration: comments and attachments with safe rendering, notifications and assignment history. |
| M38-F07 | Reports: completion counts, overdue tasks, readiness linkage for mandatory operational checks (not just score). |

**Working flow:** Create milestone -> assign tasks -> execute -> submit evidence -> mark done -> update progress/readiness.

**Acceptance criteria:** Task due dates render correctly; unauthorized user can't mark others' restricted task done; dependency cycle rejected; readiness critical gate still enforced.

### G. Governance & Reporting

#### M39 — Approval Center — មជ្ឈមណ្ឌលអនុម័ត

**Priority:** P0  
**Baseline:** Specialized pending payment/adjustment/handover/variance views exist; shared engine  
**Authorized actors:** Owner / Manager / Finance / requester  
**MVC pages/actions:** event /approvals; /approvals/{id}; /approvals/{id}/approve; /reject; /revise; /cancel; /resubmit  
**Persistence:** approval_request, approval_version, approval_step, approval_decision, approval_policy, attachment

| Feature ID | Implementation requirement |
|---|---|
| M39-F01 | Unified inbox: pending assigned/eligible approvals, submitted by me, completed/rejected, filters by type/state/date/event, counts from real DB. |
| M39-F02 | Typed request targets: activation, digital verification, correction/refund, handover, variance, finalization; budget/expenses/amendment when enabled. |
| M39-F03 | Policy: mandatory reviewer permission, maker-checker, configurable sequential/parallel review (P1), no missing reviewer; immutable policy snapshot on submission. |
| M39-F04 | Request detail: original/proposed values, target version, evidence, actor, reason, status and decision history; redact unnecessary sensitive fields. |
| M39-F05 | Actions: approve/reject/request revision/cancel, mandatory reason where required; re-submit new version; reject stale or already-decided requests. |
| M39-F06 | Execution integration: approved action service performs validated transaction or waits for actual refund/transfer execution; no generic status bypass. |
| M39-F07 | Notifications and audit: transactional outbox, actor and decision, pending age and reminders; no duplicate posting from repeat clicks. |

**Working flow:** Submit -> route eligible reviewer(s) -> review evidence -> decide -> execute permitted effect -> audit/notify.

**Acceptance criteria:** Requester cannot approve own money request; two reviewers race safely; stale target blocks approval; rejected request posts nothing; missing reviewer prevents submission with actionable message.

#### M40 — Notifications — ការជូនដំណឹង

**Priority:** P1  
**Baseline:** New  
**Authorized actors:** Authenticated user / configured system workers  
**MVC pages/actions:** /notifications; /notifications/{id}/read; /notifications/read-all; /profile/notification-settings  
**Persistence:** notification, notification_preference, outbox_event, notification_delivery, notification_template

| Feature ID | Implementation requirement |
|---|---|
| M40-F01 | In-app inbox: unread count, read/unread, archive, pagination, scoped links; user sees own notifications only. |
| M40-F02 | Trigger events: invitation, assignment, readiness blocker, pending payment/review, decision, cash variance, upcoming event and tasks. |
| M40-F03 | Outbox: persist event in business transaction, worker claims with locking, retry/backoff, unique notification/delivery key; failures not rollback confirmed gift. |
| M40-F04 | Channels: in-app default, email when SMTP configured, optional authorized Telegram/SMS provider integration; record actual sent/failed status. |
| M40-F05 | Preferences: language, opt-in channels, quiet periods, required security notifications; do not disclose gift amounts in external notification previews by default. |
| M40-F06 | Templates: localized subject/body, safe variables, no unsafe rich HTML; no tokens/secrets in logs. |
| M40-F07 | Admin health: delivery retries, dead-letter review and safe resend with authorization; no duplicate gift transaction. |

**Working flow:** Business commit writes outbox -> worker delivers in-app/eligible channel -> user reads scoped notification -> mark read.

**Acceptance criteria:** Rollback no notification; worker redelivery creates one inbox item; other-user ID denied; absent mail config records disabled/failed not sent; link respects revoked membership.

#### M41 — Dashboard & Analytics — វិភាគទិន្នន័យ

**Priority:** P0  
**Baseline:** Basic event stats exist; charts/filters/performance expansion  
**Authorized actors:** Owner / Manager / Finance / scoped operational staff  
**MVC pages/actions:** event /; /analytics; /analytics/print; /dashboard  
**Persistence:** ledger_entry, gift, payment, guest_attendance, cashier_shift, cash_movement, report_snapshot

| Feature ID | Implementation requirement |
|---|---|
| M41-F01 | KPI cards: invited households and persons, actual attendees, attendance rate, confirmed distinct gifts, net original USD/KHR, converted estimate, pending count/value, active shifts, variance by currency. |
| M41-F02 | Charts: gifts by hour/day, payment method, bride/groom/shared, group, station; all amounts derived from same authorized ledger query and historical snapshot rates. |
| M41-F03 | Operational dashboard: cashier own shift/receipts and next action; reception attendance/seating only; finance review queue; owner full authorized view. |
| M41-F04 | Global filters: date/time range, event, currency, side, group, method, station, cashier, effective status; query parameters persist across views/export. |
| M41-F05 | Time grouping: UTC storage, Asia/Phnom_Penh display and boundaries; explicit handling of zero denominator and empty results; no fake data. |
| M41-F06 | Drill-down: click metric/series to relevant filtered table; maintain permission and scope; optional accessible table alternative to charts. |
| M41-F07 | Refresh: server render and manual/controlled auto-refresh without duplicate submissions; avoid exposing unauthenticated JSON endpoints; performance indexes and aggregate queries. |

**Working flow:** Choose event/filter -> query authorized projections -> render metrics/charts -> drill down or export -> totals consistent.

**Acceptance criteria:** Dashboard USD/KHR equals ledger with same filter; pending not included; receptionist no financial chart; filter date boundary correct; empty state no NaN; 10k guest load tested.

#### M42 — Reports & Export — របាយការណ៍

**Priority:** P0  
**Baseline:** CSV/browser print exist; native XLSX/PDF and full report library new  
**Authorized actors:** Owner / Manager / Finance / specific export grant  
**MVC pages/actions:** event /reports; /reports/{type}; /reports/{type}/export; /exports/{id}; /reports/print  
**Persistence:** report_definition, report_snapshot, export_job, attachment, audit_log

| Feature ID | Implementation requirement |
|---|---|
| M42-F01 | Report catalog: wedding summary, gift book, bride/groom/shared, guest directory/attendance/group, invitation/RSVP, seating, payments/method, pending verification, currencies/FX, ledger, cashier/shift/station, handover, reconciliation/variance, adjustment/refund, nonmoney items, historical/outgoing, budget/expense/vendor, user activity, approval/audit and final report. |
| M42-F02 | Shared query layer: identical filters, scope, original currency/FX policy, date range and totals across dashboard, report and export; page and grand totals labeled. |
| M42-F03 | CSV: UTF-8 BOM when useful, quote correctly, formula-injection mitigation for untrusted text; no secrets/private fields without explicit permission. |
| M42-F04 | XLSX: real workbook via compatible library, typed numeric amounts, Khmer strings, headers/freeze/filter, totals and metadata sheet; no fake .xlsx extension. |
| M42-F05 | PDF/print: server-generated PDF or documented supported renderer with Khmer shaping/embedded permitted fonts, page breaks, page numbers, title/event/filters, footer/date, no clipped table. |
| M42-F06 | Export jobs: for large reports authorized asynchronous server worker with progress/status, private storage, expiring scoped download and cleanup; synchronous small reports allowed. |
| M42-F07 | Final report snapshot: immutable version with owner approval, scope/parameters/ledger cutoff and reconciled balances; old versions readable after amendments. |
| M42-F08 | Export audit: actor/time/type/filter/row count, recheck permission at download, prevent stale grants and public link enumeration. |

**Working flow:** Select report -> filter -> preview -> export/print -> authorized download -> audit; final report version approved before completion.

**Acceptance criteria:** CSV/XLSX/PDF totals identical to screen; Khmer readable; formula-like guest name harmless; unauthorized export/download denied; 10k rows complete, not silently truncated.

#### M43 — Completion & Archive — បញ្ចប់ និងរក្សាទុកកម្មវិធី

**Priority:** P0  
**Baseline:** Completion/archive gates exist; snapshot and controlled amendment enhancement  
**Authorized actors:** Owner / independent Finance review  
**MVC pages/actions:** event /completion; /completion/submit; /completion/approve; /complete; /archive; /amendments  
**Persistence:** wedding_status_history, completion_check, report_snapshot, completion_approval, event_amendment

| Feature ID | Implementation requirement |
|---|---|
| M43-F01 | Start reconciliation: stop new gifts/shifts and ordinary check-ins/config changes; allow authorized pending verification, cash count, handover and adjustments only. |
| M43-F02 | Completion checklist: no pending payments/adjustments/refund execution/handovers/variance review/open shifts; central custody accounted, final report generated and reviewed. |
| M43-F03 | Blocker UI: show counts and actionable links; backend re-evaluate in locked transaction; do not rely on readiness percentage. |
| M43-F04 | Final report approval: independent finance review then owner completion, immutable version and generated time; no financial posting just for completion. |
| M43-F05 | Archive: read-only event, gift book and report access; preserve historical IDs, audit and authorized downloads; no hard delete. |
| M43-F06 | Exceptional amendment (P1): request reason/evidence, independent approval, narrowly scoped allowed operation, compensating entries and new snapshot/version; do not reopen general edits. |
| M43-F07 | Cancellation: only eligible unposted events, reason and retained history; active events with money must reconcile. |

**Working flow:** ACTIVE -> RECONCILING -> resolve blockers -> final review/snapshot -> owner completes -> archives -> controlled amendment only if authorized.

**Acceptance criteria:** Pending payment/open shift blocks completion; no gifts is valid if all other gates met; archive rejects write; old final snapshot stable after amendment; concurrent completion and recording safe.

#### M44 — Audit Logs — កំណត់ត្រាសកម្មភាព

**Priority:** P0  
**Baseline:** Append-only event/platform history exists; diffs/export/traceability  
**Authorized actors:** Super Admin for platform / Owner & Finance for event  
**MVC pages/actions:** /admin/audit; event /audit; /audit/{id}; /audit/export  
**Persistence:** audit_log, audit_access_event, correlation_context

| Feature ID | Implementation requirement |
|---|---|
| M44-F01 | Capture account, authentication, membership/role, event, guest, attendance, payment, gift, cash, approval, settings and export actions with actor, target, scope and UTC timestamp. |
| M44-F02 | Sanitized before/after values and reason for sensitive edits, request correlation ID, outcome; never credentials, full tokens, password hash or unnecessary private data. |
| M44-F03 | Append-only DB controls and service permissions; failure to persist critical financial audit aborts financial transaction. |
| M44-F04 | Directory/detail: filter actor/action/module/target/date, stable pagination; accessible event-only and platform-only views. |
| M44-F05 | Export and access: separate permission, mask data, track audit report access/export; platform admin metadata only. |
| M44-F06 | Retention and integrity: documented retention policy, restricted backup/maintenance, anomaly detection; no promise of immutability against privileged DBA. |

**Working flow:** Business mutation -> audit appended in same transaction -> authorized review/search/export -> security monitoring.

**Acceptance criteria:** Ledger change and audit commit together; unauthorized audit read denied; attempted delete/update rejected; sensitive tokens absent; platform audit doesn't expose private gifts.

### H. System Administration

#### M45 — Super Admin & Admin — គ្រប់គ្រងប្រព័ន្ធ

**Priority:** P0  
**Baseline:** Basic counts, directory, account actions and audit exist; expanded control center  
**Authorized actors:** Super Admin / Admin with limited scope  
**MVC pages/actions:** /admin; /admin/users; /admin/workspaces; /admin/events; /admin/audit; /admin/health; /admin/support  
**Persistence:** app_user, workspace, wedding, platform_setting, support_request, admin_action

| Feature ID | Implementation requirement |
|---|---|
| M45-F01 | Separate admin layout and dashboard: real total/enabled users, event counts by state, workspace counts, registration trend; subscription/support stats only once modules enabled. |
| M45-F02 | Account management: delegate M04, protect admin roles, no self/last Super Admin disable, invite and revoke safely. |
| M45-F03 | Workspace/event metadata directory: status, owner/contact as permitted, support triage; no automatic private gift totals or guest roster. |
| M45-F04 | Master data and role management: scoped access to M05/M09/M46; Super Admin only sensitive global configuration. |
| M45-F05 | Support inbox: contact requests, status OPEN/IN_PROGRESS/RESOLVED, assignment, comments and privacy-aware data; no hidden impersonation. |
| M45-F06 | Operational system health: application/DB status, migration version, worker backlog, last backup; no secret values or raw stack traces exposed. |
| M45-F07 | Admin audit and exports: role-restricted filters, counts and action history; log configuration changes. |
| M45-F08 | Maintenance mode: explicit confirmation, public notice, protect active event operations; prefer graceful scheduled change; do not silently interrupt financial commit. |

**Working flow:** Privileged user logs in -> admin dashboard -> permitted management action -> validate scope -> audit -> update counts.

**Acceptance criteria:** Admin can't create Super Admin or inspect unrelated gifts; client direct admin denied; data from database not fixtures; maintenance avoids partial transactions.

#### M46 — System Settings & Master Data — ការកំណត់ប្រព័ន្ធ

**Priority:** P0  
**Baseline:** Basic event FX/settings exist; full scoped settings new  
**Authorized actors:** Super Admin / Workspace Owner / Event Owner  
**MVC pages/actions:** /admin/settings; /admin/master-data; /workspaces/{id}/settings; event /settings  
**Persistence:** platform_setting, workspace_setting, wedding_settings, master_data_value, setting_history, template_version

| Feature ID | Implementation requirement |
|---|---|
| M46-F01 | General branding: application name/logo/contact, color palette, receipt and invitation templates; validate assets and contrast. |
| M46-F02 | Localization: English/Khmer default and switching, timezone/date/number formats; settings precedence platform -> workspace -> event -> user where applicable. |
| M46-F03 | Master data: ceremony type, guest relation/group defaults, payment methods, currencies, item/expense categories; stable codes, localized labels, active flag. |
| M46-F04 | Financial settings: accepted currencies, FX policy, receipt numbering, rounding, cash review policy; critical changes versioned and validate event state. |
| M46-F05 | Approval/notification settings: route eligible reviewers, channel configuration, template language and retention; maker-checker cannot be disabled by ordinary event setting. |
| M46-F06 | File settings: allowlisted types, size/count, storage endpoint and retention; secrets from environment not editable plaintext. |
| M46-F07 | Security/retention: session policy, rate limits, archive rules and approved privacy policy; protect referenced historical data. |
| M46-F08 | Settings history: before/after sanitized values, scope, actor, effective date; reset to inherited default with explicit confirmation. |

**Working flow:** Select settings scope -> edit eligible values -> validate/dependency check -> save/version -> propagate only intended future behavior.

**Acceptance criteria:** Workspace setting does not leak across tenants; disabling used code preserves history; changing FX not retroactive; unauthorized setting write denied; secrets never rendered.

#### M47 — Security, Backup & Recovery — សុវត្ថិភាព និងម្រុងទុក

**Priority:** P0  
**Baseline:** Session/CSRF/BCrypt and DB controls exist; production hardening and tested recovery needed  
**Authorized actors:** Security administrator / deployment operator  
**MVC pages/actions:** /admin/health; /admin/backups (metadata only); /account/security; CLI backup/restore scripts  
**Persistence:** backup_run, restore_verification, security_event, attachment, user_session; external secure backup storage

| Feature ID | Implementation requirement |
|---|---|
| M47-F01 | Authentication/authorization hardening: CSRF, session fixation defense, revocation, rate limits, protected admin bootstrap, least privilege and event ownership checks on all endpoints. |
| M47-F02 | Database integrity: prepared SQL, scoped FKs, check/unique constraints, transactional locks, separate migration/runtime roles, immutable financial tables, connection pool limits. |
| M47-F03 | Web security: HTTPS, secure cookies, CSP/headers, output escaping, rich-text sanitization, safe redirects, no directory listing, dependency scanning and no secrets in logs. |
| M47-F04 | File security: private storage outside public static directory, random object keys, MIME/signature validation, size/decompression limits, malware scanning when available, access on every download. |
| M47-F05 | Backup: scheduled PostgreSQL pg_dump or managed PITR, encrypted storage, retention policy, backup metadata and alerts; never store live backup in public web root. |
| M47-F06 | Restore drill: restore into isolated DB, verify schema, record counts, ledger sums, access and attachments; document recovery steps, actual RPO/RTO achieved. |
| M47-F07 | Observability: safe structured logs/correlation IDs, health metrics, alerting for DB/worker errors and disk/backup failure; restricted management endpoints. |
| M47-F08 | Privacy: minimum PII, scoped exports, retention/anonymization where permitted, audit and incident response; prohibit demo data/credentials in production. |
| M47-F09 | Network outage: online-first, visible error, preserve original request key for safe retry, emergency paper log with later reviewed import; offline sync deferred until robust conflict tests. |

**Working flow:** Deploy securely -> monitor -> backup -> restore drill -> validate and document -> remediate findings before real-event pilot.

**Acceptance criteria:** CSRF/IDOR/XSS/SQL injection/unsafe files rejected; backup restores ledger exactly; session revocation works; concurrent retries once; unavailable storage/DB gives honest failure.

### I. Commercial Management

#### M48 — Subscription & Billing — កញ្ចប់សេវាកម្ម

**Priority:** P3  
**Baseline:** New; commercial features after validated core  
**Authorized actors:** Super Admin / Workspace billing owner  
**MVC pages/actions:** /pricing; /workspaces/{id}/billing; /billing/plans; /billing/invoices/{id}; /admin/plans; /admin/subscriptions  
**Persistence:** subscription_plan, plan_version, plan_entitlement, subscription, billing_invoice, billing_payment, billing_event, promotion

| Feature ID | Implementation requirement |
|---|---|
| M48-F01 | Plan CRUD/versioning: Free, Personal, Pro, Business; published features, event/staff/guest/export limits and currency/prices configured by owner, not invented in code. |
| M48-F02 | Entitlements: centrally enforce server-side feature/usage limits in transactions; UI explains limits; historical read/export access policy preserves customer records. |
| M48-F03 | Subscription lifecycle: TRIAL, ACTIVE, PAST_DUE, CANCELLED, EXPIRED; effective dates and renewal policy; clear user consent to paid plan/changes. |
| M48-F04 | Billing invoice: number, workspace, plan version, price/currency, tax fields only per approved policy, invoice status, actual payment reference and PDF. |
| M48-F05 | Payment integration: use authorized billing provider only after credentials/contract/configuration; signed callbacks, unique event IDs and reconciliation; manual verified payment fallback if business approves. |
| M48-F06 | Upgrade/downgrade/cancel: preview effective date and price/proration policy; preserve records; no deletion or sudden interruption of active wedding recording due to billing without explicit policy. |
| M48-F07 | Promotions/trial limits: validated code, expiry, redemption count and eligibility; no bypass of entitlements. |
| M48-F08 | Admin revenue reports: actual confirmed platform billing payments only, separate from customer wedding gifts, refunds and outstanding invoices. |

**Working flow:** Select published plan -> review price/terms -> authorized payment or trial -> activate entitlement -> renewal/cancellation -> preserve data.

**Acceptance criteria:** No price/provider configured means checkout disabled; forged callback not accepted; simultaneous limit use enforced; billing revenue separate from gift ledger; expired plan never erases history.


## 7. Professional Java MVC architecture

Use feature-first packaging under the existing package name. Refactor incrementally instead of introducing 48 empty packages or duplicating controllers. Related modules may share a service boundary (e.g. gift, payment and ledger), but each requirement must be traceable.

```text
ChamNongDai-SpringMVC/
├── pom.xml
├── mvnw / mvnw.cmd / .mvn/          # checked-in Maven wrapper when available
├── compose.yaml                     # PostgreSQL dev environment
├── Dockerfile                       # reproducible application build
├── .env.example                     # no real secrets
├── README.md
├── docs/
│   ├── MVP-HANDOUT.md               # this master specification
│   ├── IMPLEMENTATION-STATUS.md
│   ├── BUSINESS-RULES.md
│   ├── DATABASE-ERD.md
│   ├── ROUTES.md
│   ├── PERMISSION-MATRIX.md
│   ├── ACCEPTANCE-TESTS.md
│   ├── FEATURE-TRACEABILITY.md
│   ├── DEPLOYMENT.md
│   └── RELEASE-NOTES.md
├── scripts/                         # backup, restore, local bootstrap
└── src/
    ├── main/
    │   ├── java/com/assignment/chamnongdai/
    │   │   ├── ChamNongDaiApplication.java
    │   │   ├── config/              # MVC, locale, clock, storage, admin seed
    │   │   ├── security/            # security filter, principal, permission resolver
    │   │   ├── common/              # exceptions, money, validation, paging, time
    │   │   └── modules/
    │   │       ├── identity/        # M02–05
    │   │       ├── publicsite/      # M01
    │   │       ├── workspace/       # M06
    │   │       ├── dashboard/       # M07, M41
    │   │       ├── event/           # M08–12, M43
    │   │       ├── guest/           # M13–15, M18
    │   │       ├── invitation/      # M16–17
    │   │       ├── seating/         # M19
    │   │       ├── gift/            # M20–23
    │   │       ├── history/         # M24–25
    │   │       ├── payment/         # M26–29
    │   │       ├── cash/            # M30–33
    │   │       ├── adjustment/      # M34
    │   │       ├── planning/        # M35–38
    │   │       ├── approval/        # M39
    │   │       ├── notification/    # M40
    │   │       ├── reporting/       # M42
    │   │       ├── audit/           # M44
    │   │       ├── admin/           # M45
    │   │       ├── settings/        # M46
    │   │       ├── operations/      # M47
    │   │       └── billing/         # M48
    │   └── resources/
    │       ├── application.properties
    │       ├── application-dev.properties
    │       ├── application-prod.properties
    │       ├── messages.properties
    │       ├── messages_km.properties
    │       ├── db/migration/V1__schema.sql ...
    │       ├── static/
    │       │   ├── css/ (tokens, layout, components, forms, dashboard, print)
    │       │   ├── js/  (forms, search, chart, scan, interaction)
    │       │   ├── images/brand.png
    │       │   └── vendor/ (pinned Bootstrap assets and licensed assets)
    │       └── templates/
    │           ├── layouts/ (public, client, admin, cashier, reception, print)
    │           ├── fragments/ (head, navbar, sidebar, footer, alert, breadcrumb,
    │           │               pagination, form-errors, status, empty-state, modal)
    │           ├── public/ auth/ dashboard/ admin/ workspace/ event/
    │           ├── guest/ invitation/ seating/ gift/ payment/ cash/
    │           ├── approval/ report/ history/ planning/ settings/ billing/
    │           └── error/ (400, 403, 404, 409, 500, 503)
    └── test/
        ├── java/com/assignment/chamnongdai/ (unit, MVC, integration, concurrency)
        └── resources/ (test profiles, fixtures)
```

Inside a feature boundary: `controller`, `service`, `repository`, `model`, `dto`, `validation` and optional `enums`. Do not add interfaces solely for naming convention; create them when multiple implementations or genuine boundary useful. Use JDBC and typed records/row mappers or DTOs; no ORM migration necessary. All parameterized SQL in repositories; shared transaction services own domain decisions. Spring MVC handlers should be small, predictable, and easy to test. Use `@Transactional` on public service methods called through Spring proxy, not on self-invoked private methods. Avoid giant generic CRUD for ledger or status fields.

### Illustrative MVC pattern (adapt to actual code)

```java
@Controller
@RequestMapping("/events/{event}/guests")
public class GuestController {
    private final GuestService guests;
    public GuestController(GuestService guests) { this.guests = guests; }

    @GetMapping
    public String index(@PathVariable long event,
                        @RequestParam(defaultValue = "") String q,
                        Principal principal, Model model) {
        model.addAttribute("guests", guests.search(event, principal.getName(), q));
        return "guest/index";
    }

    @PostMapping("/save")
    public String save(@PathVariable long event,
                       @Valid @ModelAttribute("form") GuestForm form,
                       BindingResult errors, Principal principal,
                       Model model, RedirectAttributes flash) {
        // Service must independently enforce event membership and mutation permission.
        if (errors.hasErrors()) {
            guests.populateAuthorizedFormModel(event, principal.getName(), model);
            return "guest/form";
        }
        guests.save(event, principal.getName(), form);
        flash.addFlashAttribute("successKey", "guest.saved");
        return "redirect:/events/" + event + "/guests";
    }
}
```

This is illustrative, not a drop-in class; implement real DTO/service definitions and exception handling. Form validation re-render must reload all authorized dropdowns. Handle business conflicts with localized field/global errors or 409 where appropriate. Authentication failures must not leak private entity existence. Never bind a database entity directly from unrestricted form fields. Explicitly allowlist writable DTO properties. Use `@ControllerAdvice` for safe errors, authenticated context and locale; avoid broad exception swallowing.

### Thymeleaf fragments and forms

```html
<!-- templates/fragments/navbar.html -->
<header xmlns:th="http://www.thymeleaf.org" th:fragment="navbar">
  <nav class="navbar navbar-expand-lg" aria-label="Main navigation">
    <a class="navbar-brand" th:href="@{/}">ChamNongDai — ចំណងដៃ</a>
  </nav>
</header>

<!-- templates/layouts/client.html -->
<html lang="en" xmlns:th="http://www.thymeleaf.org"
      th:fragment="shell(title, content)">
<head>
  <title th:text="${title} + ' | ChamNongDai'">ChamNongDai</title>
  <link rel="stylesheet" th:href="@{/vendor/bootstrap/bootstrap.min.css}">
  <link rel="stylesheet" th:href="@{/css/app.css}">
</head>
<body>
  <header th:replace="~{fragments/navbar :: navbar}"></header>
  <div class="app-shell">
    <aside th:replace="~{fragments/sidebar :: sidebar}"></aside>
    <main id="main-content" class="workspace">
      <div th:replace="~{fragments/alerts :: alerts}"></div>
      <section th:replace="${content}"></section>
    </main>
  </div>
  <footer th:replace="~{fragments/footer :: footer}"></footer>
</body>
</html>
```

Use `th:object`, `th:field`, `th:errors`, `th:action`, `th:each`, `th:if`, `th:text`, `th:href`, `th:src`, `th:classappend`, `#{message.key}`. Verify automatic CSRF hidden input on generated POST forms; if manually constructed, include token according to Spring Security configuration. Use only escaped `th:text` for user data unless sanitized explicit rich content. Set `<html lang>` to actual locale, not permanently en. Avoid unsafe `th:utext` on user content. Permission-aware fragments hide unavailable actions but never replace service authorization.

## 8. Database design and migration strategy

Use PostgreSQL with UTC `TIMESTAMPTZ` for instants, local date only where semantically a date, stable bigint IDs to match V1 or UUIDs for external tokens. Use explicit foreign keys and indexed scope columns. All event-scoped entities have event ID and workspace consistency via composite references or enforced join constraints. Every reference supplied by user is revalidated in service. Do not duplicate currency totals in mutable cache columns unless transactional consistency is guaranteed and ledger remains authoritative.

### Logical ERD (core)

```mermaid
erDiagram
  APP_USER ||--o{ WORKSPACE_MEMBER : joins
  WORKSPACE ||--o{ WORKSPACE_MEMBER : contains
  WORKSPACE ||--o{ WEDDING : owns
  WEDDING ||--o{ EVENT_MEMBER : assigns
  APP_USER ||--o{ EVENT_MEMBER : participates
  WEDDING ||--o{ GUEST_GROUP : defines
  WEDDING ||--o{ GUEST : registers
  GUEST_GROUP o|--o{ GUEST : classifies
  GUEST ||--o{ GUEST_ATTENDANCE : checks_in
  GUEST ||--o{ GIFT : gives
  GIFT ||--o{ PAYMENT : contains
  GIFT ||--o{ GIFT_ITEM : contains
  PAYMENT ||--o{ LEDGER_ENTRY : posts
  PAYMENT ||--o{ ADJUSTMENT : adjusts
  GIFT ||--o{ RECEIPT_VERSION : acknowledges
  WEDDING ||--o{ STATION : operates
  STATION ||--o{ CASHIER_SHIFT : hosts
  CASHIER_SHIFT ||--o{ CASH_MOVEMENT : records
  CASHIER_SHIFT ||--o{ CASH_RECONCILIATION : reconciles
  WEDDING ||--o{ CASH_CUSTODY_ACCOUNT : tracks
  WEDDING ||--o{ APPROVAL_REQUEST : reviews
  WEDDING ||--o{ REPORT_SNAPSHOT : finalizes
  WEDDING ||--o{ AUDIT_LOG : audits
```

### Critical entity field contract

| Entity | Required attributes / constraints (map to actual V1 names first) |
|---|---|
| app_user | id, normalized unique email, display name, password hash, role/status, verified_at, created/updated, version |
| workspace / membership | id, owner, type, name, status; unique workspace/user membership; role scope |
| wedding | id, workspace, owner, unique code, type, name, couple/host fields, venue, start/end, zone, status, current rate, version |
| event_member | event, user, role/membership status; unique event/user; protect owner |
| guest | event, code, name, normalized search fields, side, group, invited/attended projection, archived, version; group FK same event |
| gift | event, guest, unique code, giver/side/group snapshot, actor/station, timestamps, request key/hash |
| payment | event, gift, currency, positive amount, method, receiving account/ref, rate snapshot, original status, actor/shift, version; composite event FK |
| ledger_entry | event, payment, signed amount, currency/rate, source type/id, posting key, actor, posted_at; unique posting source; append-only |
| cashier_shift | event, station, actor, state, opening amounts, opened/closed, count/reconciliation version; partial unique active shift constraints |
| cash_movement | event, shift or custody account, signed amount, currency, source type/id, transfer link, posted_at; immutable and deduplicated |
| handover/custody_transfer | source, destination, currency, amount, state, requester, receiver/reviewer, version, receipt evidence |
| adjustment/refund_execution | target payment, kind, signed delta or reserved refund, reason, state, maker/checker, target version, execution reference |
| approval_request | typed target, event/workspace, immutable proposed snapshot, policy/version, status, maker/checker, decisions |
| report_snapshot | event, report type/version, cutoff, query parameters, totals, hash, approval and private file reference |
| audit_log | event/workspace nullable where platform, actor, target/action, reason, sanitized values, timestamp, correlation id; append-only |
| idempotency_request | scope, operation, actor, key, normalized payload hash, result reference, state; unique scoped key |
| attachment | owner/scope, object key, display filename, media type, size/hash, visibility, scan status, retention |
| outbox_event | event scope, event type, payload version, idempotency key, state, attempts, next attempt, created time |

Additional logical tables are listed under each module. Consolidate overlapping requirements appropriately; e.g. do not create both duplicate payment-reference tables and fields without a reason. Define physical schema, types, indexes, and ownership in `docs/DATABASE-ERD.md` before adding migrations. Migration naming example (adjust after inspecting existing history):

| Migration sequence | Scope |
|---|---|
| V1 | Preserve existing schema exactly |
| V2 | Baseline compatibility fixes, scope/index improvements and safe constraints |
| V3 | Workspace migration, memberships, roles/permissions and user security |
| V4 | Event lifecycle/history, readiness, guest/attendance enhancements |
| V5 | Payment/ledger idempotency, custody accounts, adjustments, reconciliation |
| V6 | Approval/audit/outbox/report/receipt snapshots |
| V7+ | Invitation/RSVP/seating, family history, planning, billing as incremental features |

Backfill nullable new fields and verify before adding NOT NULL or FK constraints. Avoid disabling constraints to make migration pass. Test migration on sanitized V1 fixture including completed wedding and pending payments; verify old ledger amounts and row counts before/after. Do not change already-applied V1 checksum. Roll forward with corrective migration rather than deleting records. Index event/date/status, scope membership, guest search, payment ref, approval state, cash shift, ledger source, export jobs and notification recipient; use EXPLAIN/ANALYZE on representative synthetic data.

## 9. UI/UX specification

Brand: **ChamNongDai — ចំណងដៃ**, tagline “Every Gift, Every Memory.” Use supplied brand image; do not assume trademark rights or domain availability. Aim for modern Cambodian-inspired elegance and efficient operations, not decorative overload.

| Token | Value / rule |
|---|---|
| Primary | #9F1239 deep rose |
| Accent | #C89A4B wedding gold; decorative accents, not low-contrast body text |
| Background | #F8F7FA / warm white |
| Surface | #FFFFFF |
| Text | #232434 |
| Muted text | accessible slate |
| Success / warning / error | accessible semantic colors plus text/icon, not color alone |
| Typography | Public Sans or suitable Latin fallback; Battambang/Noto Sans Khmer or suitable Khmer fallback; use permitted licensed font assets |
| Spacing | 4/8 px system, 12–16 px cards, readable forms and consistent padding |
| Responsive | desktop sidebar, tablet collapsible nav, mobile offcanvas or bottom cashier nav; 44px touch targets |

### Screens and navigation

| Surface | Required pages and primary components |
|---|---|
| Public | responsive navbar, hero, benefits, how it works, plans, FAQ, support, footer, terms/privacy |
| Authentication | login/register/verify/reset, inline errors, password controls, secure session notices |
| Admin | sidebar, overview cards/charts, users and role tables, scoped workspace/event metadata, settings, audit, system health |
| Client | dashboard, event switcher, event creation wizard, preparation/readiness, guests, gifts, reports, team, settings |
| Event navigation | overview, guest groups/import, attendance, invitations/RSVP/seating, record/gift book/items/receipts, payments/currency/ledger, cash/stations/shifts/reconciliation, approvals, reports, archive |
| Cashier | active shift banner, large quick record form, guest search, own gift history, print, handover/count, connection state |
| Reception | search/check-in, actual count, walk-in, QR scan fallback, table lookup, no money fields |
| Finance | pending payment and approval queues, original versus proposed values, ledger/custody reports, reconciliation |
| Guest | private invitation page, consented event content, RSVP, optional authorized QR/account instructions; no admin navigation |

Standard list page: breadcrumb/title, concise summary, primary action, search/filter bar, responsive table, meaningful empty state, row action dropdown, stable pagination and export controls. Standard forms: visible labels, required indicator, localized inline validation, preserved values on failure, clear submit/cancel, disabled double-submit with safe retry, confirmation for destructive or financial action. Show exactly what will change (old/new amount, currency, effect). Dashboard uses real aggregate data; chart tooltips and text/table alternative. Keep the cashier flow efficient (search/select -> four currency/method fields or item -> confirm -> save/next). Do not force unnecessary personal details during busy wedding operation. Use accessible focus, keyboard navigation, reduced motion, contrast, error summary and meaningful status labels. Responsive check at 360, 768, 1024 and 1440px widths, and print A4/A5. Test Khmer glyph shaping, numbers, dates and wrapping in both browser and PDF. All links/actions must work and honor scope; hidden future modules should not appear as working features.

## 10. Non-functional requirements, deployment and operations

Targets are proposed, not measured. Validate in real environment and document results.

| Area | Acceptance target |
|---|---|
| Capacity | 10,000 guests and 20,000 gifts per event; at least 30 concurrent operational users; no silent caps |
| Performance | p95 guest lookup <= 500ms, simple gift commit <= 1s under agreed synthetic load excluding user network; record actual benchmarks |
| Reliability | Atomic postings, zero duplicate confirmed receipts for identical request, no lost confirmed entries in tests |
| Availability | Target 99.9% during supported operation subject to deployment infrastructure; monitor actual availability |
| Recovery | Target RPO <= 5 minutes and RTO <= 30 minutes only with appropriate PITR/backup infrastructure; measure restore drill |
| Accessibility | WCAG 2.2 AA design target; verify keyboard, contrast, screen reader labels and localized errors |
| Localization | All user-facing text and validation English/Khmer; UTF-8, timezone-aware; no untranslated keys |
| Security | Deny by default, TLS, secure cookies, CSRF, BCrypt, session revocation, least privilege, rate limits; independent review before live use |
| Privacy | Minimum data, protected uploads/exports, consented publication, scoped retention policy; never expose gift amounts publicly |

### Environment configuration

Keep development defaults clearly separated from production. Existing project uses `DB_URL`, `DB_USER`, `DB_PASSWORD`, `PORT`, `SUPER_ADMIN_EMAIL`, `SUPER_ADMIN_PASSWORD`. Document required environment variables and fail fast for missing production credentials; no committed secrets. Add `SPRING_PROFILES_ACTIVE`, public base URL, storage configuration, SMTP configuration, backup destination, provider feature flags and other actual required variables. No provider enabled without validated configuration. Production uses secure cookies and TLS via controlled reverse proxy. Keep Flyway migration owner separate from runtime DB account; establish privileges/grants explicitly. Seed administrator only when absent with secure environment-supplied password or one-use setup flow; never log password, do not reset existing admin on restart.

Local run sequence (verify commands against actual repo):

```bash
java -version
mvn -version
docker compose up -d db
mvn clean verify
mvn spring-boot:run
```

Use `./mvnw` / `mvnw.cmd` if wrapper is supplied. README must specify installed prerequisites, environment setup, creating a local Super Admin, login URL, seed/demo command restricted to dev, test execution and troubleshooting. Dockerfile builds executable JAR with reproducible versions and runs non-root. Compose defines PostgreSQL volume, health checks and dev credentials only. Production DB accessible only to authorized hosts; static assets pinned/self-hosted where possible; if CDN used, pin version, use integrity and safe CSP. Health endpoints protected except minimal health status. Document backup/restore CLI with isolated restore verification, not blind destructive production commands. Test provider sandbox separately; no real financial movement during development tests.

## 11. Cross-module workflow diagrams

### End-to-end wedding operation

```mermaid
flowchart TD
 A[Visitor registers and verifies account] --> B[Create or select workspace]
 B --> C[Create draft wedding]
 C --> D[Prepare couple, guests, staff and stations]
 D --> E[Configure currencies and verification]
 E --> F{Mandatory readiness checks}
 F -->|Missing| D
 F -->|Pass| G[Activate wedding]
 G --> H[Open cashier shift]
 G --> I[Reception checks in guests independently]
 H --> J[Record gifts]
 J --> K{Payment type}
 K -->|Cash| L[Confirm physical receipt]
 K -->|Bank or QR| M[Pending independent verification]
 M -->|Verified| L
 M -->|Rejected| N[Retain rejected record]
 L --> O[Append ledger and cash movement if cash]
 O --> P[Gift book and report projection]
 P --> Q[Begin reconciliation]
 N --> Q
 Q --> R[Resolve payments, corrections, handovers and refunds]
 R --> S[Count cash, review variance and close shifts]
 S --> T{Completion gates satisfied}
 T -->|No| R
 T -->|Yes| U[Approve immutable final report]
 U --> V[Owner completes and archives]
```

### Cash and payment reliability

```mermaid
sequenceDiagram
 participant B as Browser
 participant C as MVC controller
 participant S as Transaction service
 participant D as PostgreSQL
 B->>C: POST gift form + CSRF + idempotency key
 C->>S: Validated DTO and authenticated actor
 S->>D: Begin, lock scope, verify permissions and state
 S->>D: Check scoped request key and payload hash
 alt Existing identical request
 D-->>S: Original result reference
 else New eligible request
 S->>D: Insert gift and payment lines
 S->>D: Append confirmed cash ledger and cash movement
 S->>D: Insert audit, outbox and result reference
 end
 S->>D: Commit
 S-->>C: Gift ID
 C-->>B: Redirect to gift detail
```

## 12. Acceptance testing and traceability

Every Mxx-Fxx has a test mapping in `docs/FEATURE-TRACEABILITY.md`: requirement ID, implementation paths, migration, test ID, actual command/result, status, unresolved blocker. Module acceptance scenarios above are minimums, not substitutes for feature coverage. Include JUnit domain tests, Spring MVC tests (authentication, CSRF, binding, redirects, Thymeleaf rendering), PostgreSQL integration tests (Testcontainers or dedicated test DB), concurrency tests, browser automation and manual Khmer/mobile/print review. Use synthetic fixtures only. Do not use H2 as proof of PostgreSQL-specific locks/constraints/triggers. Ensure test isolation and deterministic clock/FX fixtures.

| Test ID | Cross-module scenario | Expected outcome |
|---|---|---|
| AT-001 | V1 database upgrade then clean install | Data preserved, checksums valid, all migrations execute |
| AT-002 | Visitor browses site; direct access to event/admin | Public renders; private routes redirect/deny without leaking records |
| AT-003 | Registration role tampering and duplicate email | CLIENT only, safe validation and no duplicate account |
| AT-004 | Login/logout/reset/session revocation | Invalid/expired credentials denied, CSRF enforced, revoked session unusable |
| AT-005 | Admin attempts protected account change | Denied; protected role/owner remains |
| AT-006 | User from workspace A accesses B by ID, query, export or file | No data leakage; no mutation |
| AT-007 | Cashier attempts another cashier's gift detail/export | Denied; own scope maintained |
| AT-008 | Receptionist loads guest directory/dashboard | No monetary data in HTML, query results, charts or downloads |
| AT-009 | Invalid/incomplete wedding configuration | No activation until critical checks satisfied |
| AT-010 | Walk-in, duplicate guest name and same-phone warning | Legitimate separate person possible after review |
| AT-011 | CSV/XLSX import with invalid rows and formula text | Preview/errors; no execution; safe commit/retry |
| AT-012 | Guest attends with no gift; absent guest gives | Both allowed; independent state |
| AT-013 | Invite token tampering/revocation and RSVP retry | Limited own access, no duplication, no gift side effect |
| AT-014 | Concurrent table assignment | Capacity never exceeded |
| AT-015 | Open two shifts on same station simultaneously | Exactly one active/review shift |
| AT-016 | Cash gift without shift | Rejected with no financial side effect |
| AT-017 | USD50 + KHR100000 at rate4000 | USD50 and KHR100000 stored, USD75 equivalent |
| AT-018 | Negative amount, excessive precision, invalid currency/FX | Validation error; no posted entry |
| AT-019 | Mixed cash/digital gift | Cash confirmed, digital pending excluded until verified |
| AT-020 | Pending digital verified twice concurrently | One confirmed ledger posting |
| AT-021 | Same bank ref on same account | Duplicate blocked; unrelated legitimate ref scopes handled |
| AT-022 | Same idempotency key, identical and altered payload | Identical returns same gift; altered rejected |
| AT-023 | Transaction failure after gift insert before ledger | All rolled back; retry safe |
| AT-024 | FX changes after gift receipt | Prior conversion unchanged |
| AT-025 | Nonmonetary gift-only entry | Valid item record, zero monetary income |
| AT-026 | Confirmed gift delete/ledger update attempt | Denied at service and DB |
| AT-027 | Requester tries own correction approval | Denied |
| AT-028 | USD100 receipt correction −50 | Net50; expected recorded cash corrected, no physical refund |
| AT-029 | Approved refund not executed | No refund ledger until actual verified return |
| AT-030 | Concurrent partial refunds exceed remaining | At most allowed net refunded, reservation respected |
| AT-031 | USD500 internal handover | Linked movements −500/+500; gift totals unchanged |
| AT-032 | Handover rejected/retried | No posting or duplicate; reservations released appropriately |
| AT-033 | Opening100 + receipts2000 − handover500 − refund50 | Expected1550; actual1540 shortage10 |
| AT-034 | USD shortage and KHR overage | Independent reconciliation; no offset by converted total |
| AT-035 | Close shift with pending cash operations | Blocked with reason |
| AT-036 | Approve/reject variance | Version retained; no false gift adjustment |
| AT-037 | Complete event while payment/shift pending | Blocked; list unresolved gates |
| AT-038 | Complete valid event with no gifts | Allowed once all other gates satisfied |
| AT-039 | Archive then attempt ordinary mutation | Denied; snapshots readable |
| AT-040 | Controlled amendment after completion | New snapshot linked to old; original preserved |
| AT-041 | Reprint receipt | Same version, no new financial entry |
| AT-042 | Dashboard vs gift book vs CSV/XLSX/PDF | Same scoped totals; filters respected; Khmer readable |
| AT-043 | Large report with 10k guests and 20k gifts | No truncation; acceptable performance measured |
| AT-044 | File upload invalid signature/path traversal/oversize | Denied, not publicly served |
| AT-045 | XSS/SQL injection/formula injection test strings | Escaped/parameterized/safe export |
| AT-046 | Audit/ledger mutation and secret logging check | Immutable restrictions; no secrets in logs |
| AT-047 | Restore backup to isolated DB | Schema, counts, ledger sums and attachment access verified |
| AT-048 | Notification worker redelivery | One logical delivery; no duplicate financial operation |
| AT-049 | Historical gift and outgoing gift import | No change to active event ledger; private contact history |
| AT-050 | Budget approved expense and actual partial payment | Separate planned/committed/paid values, no gift ledger mutation |
| AT-051 | Task dependencies, due dates and role checks | No cycles, scoped changes, correct local dates |
| AT-052 | No bank/provider credentials configured | Real automated actions disabled; manual path works |
| AT-053 | Simulated verified provider callback replay | One posting; forged callback denied; actual integration separately tested |
| AT-054 | Billing limit and callback retry | Entitlements enforced, revenue separate from wedding gifts |
| AT-055 | Mobile/desktop/print and Khmer UI review | No horizontal overflow except scrollable tables, labels legible, real actions work |
| AT-056 | Network failure/retry and emergency import | No false confirmation or duplicate; reviewed recovery |
| AT-057 | 30 concurrent users on test event | Financial invariants hold; latency benchmark documented |
| AT-058 | Disabled account with open shift recovery | Access revoked, custody resolved through authorized procedure, historical actor kept |
| AT-059 | Report export permission revoked before download | File download denied even if job generated earlier |
| AT-060 | Outbox/email/provider unavailable | Truthful failed/disabled state; core confirmed gift not lost |

## 13. Development sequence and release gates

Implement all 48 modules through staged releases, with evidence of actual completion. Priorities are recommendations; no fixed calendar commitment. Do not introduce dependency-heavy future features before the financial core passes.

| Stage | Modules / deliverables | Exit gate |
|---|---|---|
| 0 — Baseline | Inspect existing archive; fix compile/dependency/DB issues; verify legacy tests; inventory routes and schema | Successful local build/migration or explicit blocker and evidence |
| 1 — Foundation | M01–07, M45–47 foundations: auth, user, RBAC, workspace migration, layouts, admin, security | Cross-tenant and auth tests pass; no data loss on upgrade |
| 2 — Wedding/guest operations | M08, M10–15, M18, M30: event, readiness, team, guest, groups/import, attendance, stations | Owner prepares and activates event; reception flow works |
| 3 — Financial core | M20–23, M26–28, M31–34, M39: record gifts, payments, FX, ledger, shifts, handover, reconciliation, adjustments, approvals | All ledger/cash/approval/idempotency/concurrency tests pass |
| 4 — Core release | M41–44, M46–47 completion: dashboards, real reports/export, final report and archive; production hardening | End-to-end simulated wedding from registration to archive; restore drill and browser/UAT evidence |
| 5 — Enhanced operations | M16–17, M19, M29 manual, M40, P1 features in earlier modules (custom roles/MFA, invitations, notifications, structured receipts, controlled amendments) | Guest portal isolated; optional features tested; no regression in core |
| 6 — Planning and family history | M09, M24–25, M35–38: ceremony types, contacts/outgoing, budget/expenses/vendors/tasks | Separate historical and expense accounting; multiple ceremony workflows |
| 7 — Commercial | M48 and M29 provider-dependent integration, approved billing plans, real provider sandbox | Verified provider documentation/credentials, security/privacy/business approval; actual integration tests or BLOCKED_EXTERNAL |

P0 release cannot be called production-ready merely because pages exist. P1/P2/P3 features may be delivered as later increments, but do not silently omit them from full-product implementation. MFA for privileged production accounts and required security checks may be promoted before any live pilot. Offline sync and native mobile app are future expansion outside this 48-module target; do not replace reliable server-rendered MVP with them.

### Definition of done for each feature

- Actual MVC page/action implemented and connected to real service/repository; reusable templates and valid URLs.
- Server-side authorization, scope, lifecycle, input validation, meaningful error messages and safe retries verified.
- Migration and constraints present; existing data preserved; business side effects atomic, idempotent and audited.
- English/Khmer UI and messages, responsive behavior, accessible forms, real empty state and no mock-only interactions.
- Unit/integration/MVC/browser tests where applicable and traceability evidence; actual failures disclosed.
- Documentation explains operation, dependencies and known limitations. External adapter not counted as live integration until tested with real authorized provider.

### Core MVP demonstration script

1. Start PostgreSQL, migrate schema, bootstrap Super Admin securely, register two or more client users and verify accounts in local test configuration.
2. Super Admin creates an Admin and checks client account list; demonstrate private financial access is not granted by platform role.
3. Client creates workspace and wedding, sets USD/KHR accounting rate 4000, creates groups, imports guests, adds independent finance reviewer and two cashiers, configures stations, completes readiness and activates.
4. Reception checks in a guest without requiring a gift. Cashier opens a shift with USD100/KHR0 opening balance and records USD50 + KHR100000 cash gift. Confirm USD75 equivalent, receipt and gift book.
5. Record USD100 bank transfer pending; demonstrate not counted until independent bank verification. Retry same gift key and verify no duplicate.
6. Submit correction, reject self-approval, approve with another user. Request/execute a small refund with confirmed physical return; review ledger and cash expectations.
7. Transfer cash to central custodian, confirm receipt and review; count by currency, resolve any variance and close both cashier shifts.
8. Start reconciliation, resolve all blockers, approve final report and complete/archive. Export XLSX/PDF/CSV and prove totals match ledger. Attempt archived mutation and cross-event access; both denied.
9. Demonstrate later features when enabled: invitation/RSVP/seating, private historical/outgoing gifts, budget/expense/vendor/tasks, plans/entitlements. Show external providers disabled or sandbox-tested, not simulated live.

## 14. Required final Codex deliverables

- Complete updated Maven repository, not snippets; no missing template/controller references or placeholder TODO actions in delivered modules.
- Working `pom.xml`, Maven wrapper when available, environment example, PostgreSQL Docker Compose, Flyway migration files, versioned source and deployment instructions.
- All UI portals, static assets and reusable Thymeleaf fragments; localization files and printable receipts/reports.
- Test data generator restricted to development, test suite, acceptance matrix and actual test results with commands.
- `docs/IMPLEMENTATION-STATUS.md` summarizing each module, feature count, changed files, schema migrations, test status and blockers; `docs/FEATURE-TRACEABILITY.md` mapping every feature ID; `docs/ROUTES.md` listing GET/POST routes; `docs/PERMISSION-MATRIX.md`; `docs/DATABASE-ERD.md`; `docs/BUSINESS-RULES.md`; `docs/DEPLOYMENT.md`; release notes and security/backup guidance.
- Final report to user: what implemented and tested, what not tested/blocked, build/run steps and known limitations; never claim complete if required gates fail.

## 15. Source basis and implementation decisions

This handout expands the 48-module specification agreed in the preceding conversation and uses the existing `ChamNongDai-SpringMVC-MVP.zip`, original `docs/MVP-HANDOUT.md`, `docs/STATUS.md`, `pom.xml`, controller route inventory and V1 schema inventory as its baseline. Baseline status is source/documentation-derived; runtime testing was previously unavailable and was not performed while writing this specification. The full target adds workspace tenancy earlier than the prior commercial phase to avoid expensive data isolation retrofits, strengthens independent review and separates refund approval from actual execution. It also tightens default viewer access, introduces payload-hash idempotency, custody tracking and final report snapshots. These are proposed design decisions to implement and validate, not claims about existing behavior. Actual deployment sizing, legal/privacy policy, provider access, pricing and retention periods require owner approval. No source code is modified by this handout.
