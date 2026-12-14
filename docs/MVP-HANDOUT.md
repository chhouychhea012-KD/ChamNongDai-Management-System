# ChamNongDai — Complete MVP handout
**Product:** ប្រព័ន្ធគ្រប់គ្រងការកត់ចំណងដៃអាពាហ៍ពិពាហ៍ | Version 1.0.0-SNAPSHOT | Spring MVC server-rendered web application

## 1. Business problem and objectives
Replace paper gift books, reduce arithmetic mistakes, maintain an auditable original-currency gift record, coordinate wedding reception staff and reconcile physical cash. Cambodian weddings may have multiple reception stations, bride/groom guest groups, USD and KHR payments, walk-in guests and gifts from people who do not attend. Gifts are voluntary, not debt. Financial amounts and guest information must remain private. Target users are couples, families and wedding coordinators.

## 2. MVP boundaries and architecture
One deployable application with public pages, login, client workspace and administration. Every wedding has an owner and optional event members; this version uses event-scoped ownership rather than a separate organization/workspace table. No public guest financial lookup. No actual bank integration or custody of money. Bank and QR are manually verified records. No separate frontend or JSON API.

Visitor/browser → Spring Security filter chain → Spring MVC @Controller → application service (@Transactional) → Store repository (JdbcTemplate parameterized SQL) → PostgreSQL. Controller adds Model attributes and returns Thymeleaf template names; HTML forms POST to MVC actions and redirect to GET (Post/Redirect/Get). Bootstrap 5 and custom CSS style server-rendered views. JavaScript is limited to progressive enhancement, active links, entered-value preview and printing. All financial validation and authorization happen on the server.

## 3. Roles and permissions
| Role | Scope | Allowed |
|---|---|---|
| VISITOR | Anonymous | Home, about, register, login; no financial records |
| CLIENT | Platform account | Create own wedding, access assigned events |
| ADMIN | Platform | Account directory, aggregate counts, enable/disable clients; no automatic private event access |
| SUPER_ADMIN | Platform | Admin functions, create admin/client accounts, enable/disable eligible admins, platform audit; cannot disable self or another Super Admin |
| OWNER | Event | Full event access, team assignments, completion/archive |
| MANAGER | Event | Event profile, activate/reconcile, guest/station management, record gifts, review, reports |
| FINANCE | Event | View finances, verify digital payments, review adjustments/handovers/variances, reports and audit |
| CASHIER | Event | Guest registration/check-in, own shifts, own gifts, correction requests, handovers |
| RECEPTION | Event | Guest directory, guest creation/edit, attendance; no gift amounts |
| VIEWER | Event | Read-only overview, guest directory and financial reports/gift book |

Fixed permission sets are coded in `Access` and the event services. Team roles are assigned using an existing account email. Platform roles are not event privileges. Server verifies enabled account on each protected operation. No self-approval for cash adjustments, handovers or variances. Platform account creation and wedding membership assignment are separate. A second authorized staff member is essential for approvals. Public self-registration always creates CLIENT. Dynamic permission CRUD and custom roles are deferred.

## 4. Modules and functional requirements
| Module | Implemented functions and rules |
|---|---|
| Public website | Landing page, about, registration CTA, responsive rose/gold branding |
| Authentication | Registration, BCrypt hashing, email/password form login, logout, HTTP session, CSRF, disabled-account enforcement, profile editing and password change |
| Platform administration | Account directory, aggregate counts, Super Admin creation of Admin/Client, rename and enable/disable eligible accounts, platform audit |
| Client workspace | List owned/assigned weddings, create wedding, switch between accessible events |
| Wedding | Create/edit name, bride/groom, venue/date, accounting rate; owner; default station; lifecycle |
| Event staff | Assign/remove registered members, fixed role restrictions, protect active cashier shifts |
| Guest | Add and edit guests, remove guests without gifts, paginated name/phone search, bride/groom/shared, invitation count, duplicate warning with explicit override |
| Group | Create, list and rename event groups, assign guests and delete empty groups |
| Import | Paste Excel tab-separated name/phone/side/invited rows, atomic validation, max 500 |
| Attendance | Record actual persons; update count without creating gift; zero is not attended |
| Station | Create, list and rename recording stations, remove unused stations, one active/review shift per station |
| Gift | Cash and digital amounts USD/KHR, mixed payment, non-monetary description, note, giver/side snapshot, idempotency UUID |
| Payment | Cash confirmed at submission with open shift, bank/QR pending until manual approval; rejection excluded |
| Currency | USD 2 decimals, KHR integer, positive accounting rate, immutable payment rate snapshot; BigDecimal |
| Ledger | Append-only confirmed signed entries, database triggers, unique posting per payment/adjustment |
| Cashier shifts | Open balances, expected cash, physical counts, review/close, variance explanation |
| Cash handover | Request external central-custodian transfer; reviewer confirms; subtract from shift without affecting gifts |
| Correction/refund | Signed correction delta or actual refund; separate request, reviewer, balance validation, preserved history |
| Gift book | Filter by name/side, view detail, payment lines, noncash gifts and ledger |
| Receipt | Printable acknowledgment, original amounts, pending count; reprint has no financial impact |
| Dashboard | Guest records, invited/attended counts, confirmed USD/KHR and converted total, pending payment count, breakdown by wedding side |
| Reports | Currency and method totals, complete gift book, CSV compatible with Excel, browser print/PDF |
| Audit | Event actions, actor and timestamps, platform account changes, append-only history |
| Completion | No pending payments/adjustments/handovers or open shifts; owner completes and archives; no further normal changes |

## 5. Lifecycle and workflows
Wedding: DRAFT → ACTIVE → RECONCILING → COMPLETED → ARCHIVED. DRAFT may be cancelled. Activation requires configured event and station; staff setup and second reviewer are operational readiness checks, not mandatory automated gates. No reopen in MVP. All normal changes require appropriate state. A wedding can have zero gifts and not every guest is required to give. Guest attendance and contribution are independent.

Gift: select/create guest → enter four optional monetary lines and/or item → validate event, permission, decimal amounts, request UUID, bank references and open cash shift → atomically insert gift/payment and confirmed cash ledger/movements/audit → redirect to detail. Cash immediately confirmed; digital pending → confirmed or rejected. The original payment record is preserved, net confirmed value derives from ledger. Noncash gift has no invented money value. Duplicate bank reference is prevented within an event for non-rejected payments.

Currency: original USD and KHR stored separately. Converted USD equivalent = sum(USD entries) + sum(KHR entry / entry rate). Round report total to two decimals. Rate changes affect new gifts only. Example: USD 50 + KHR 100000 at 4000 = USD 75. Example rate is not live.

Cash: open shift with opening balances → confirmed cash receipts → optional handover → count by currency → expected = opening + sum(signed cash movements). The cash screen and transaction checks use the same database balance view. Variance = actual − expected. Zero variance closes directly; nonzero moves to REVIEW and requires reason + separate reviewer. Opening cash and handover are not gift income. Cash handover is to external central custody, not another tracked shift; internal double-entry transfers are future work.

Correction: request positive magnitude + INCREASE/DECREASE, or REFUND always negative → check remaining payment balance → independent review → append signed ledger delta and cash movement if applicable. Example incorrectly recorded USD100, decrease USD50, net USD50. No physical money returned for a recording correction; cash movement corrects the recorded cash expectation. Refund review means actual money has been returned. Cash correction requires original shift open; refund requires requester's open shift; no silent edits to closed shifts. A rejected request produces no ledger entry. Pending cash operations block shift close.

Completion: manager/owner starts reconciliation (no new gifts or shifts). Resolve transfers and pending operations; close shifts. Owner completes after backend checks; export report and archive. Each report reads its headline, method breakdown, and itemized gift book in one repeatable-read transaction. Final reports are live read-only projections, not independently signed report snapshots. Exceptional post-close amendments require a future controlled workflow.

## 6. MVC structure and Java conventions
```
chamnongdai/
  pom.xml
  compose.yaml
  src/main/java/com/assignment/chamnongdai/
    ChamNongDaiApplication.java
    config/BootstrapAdmin.java
    security/SecurityConfig.java, Access.java
    controller/PublicController.java, DashboardController.java,
               EventController.java, AdminController.java, ViewAdvice.java
    service/AccountService.java, WeddingService.java, FinanceService.java, GiftBookService.java, Rules.java
    repository/Store.java
  src/main/resources/
    application.properties
    db/migration/V1__schema.sql, V2__cashier_shift_balance.sql
    templates/fragments/ (layout, header, sidebar, footer, alerts, event-nav)
    templates/public/ auth/ dashboard/ event/ admin/ error/
    static/css/app.css, static/js/app.js, static/images/brand.png
  src/test/java/...
  docs/
```
`@Controller` returns HTML view names rather than JSON. `@RequestMapping` groups routes; `@GetMapping` reads, `@PostMapping` mutates; `@PathVariable` extracts event ID; `@RequestParam` binds form fields; `Principal` identifies session user; `Model` passes data to HTML; `RedirectAttributes` carries flash notices. Service owns validation, permissions, and transaction boundaries. `JdbcTemplate` parameter binding avoids interpolated user input. JPA is not required; JDBC was selected to make explicit financial queries and database constraints easy to study. This MVP uses form parameters and map-based read projections; strongly typed DTOs and finer repository/controller decomposition are follow-up refactoring.

Thymeleaf reusable fragment example:
```html
<header th:fragment="header">...</header>
<header th:replace="~{fragments/header :: header}"></header>
```
The shared `shell(title, content)` fragment supplies page layout, header, sidebar, alerts, footer and stylesheet. `th:each` renders lists, `th:text` escapes data, `th:if` controls visibility and `th:action` builds form actions (Spring Security CSRF token integration). Hiding controls is not authorization.

## 7. MVC page and action inventory
GET `/`, `/about`, `/login`, `/register`; POST `/register`, `/login`, `/logout`.
GET `/dashboard`, `/events/new`, `/profile`; POST `/events`, `/profile`, `/profile/password`.
Event prefix `/events/{event}`: GET overview, `/guests`, `/team`, `/record`, `/gifts`, `/gifts/{gift}`, `/cash`, `/approvals`, `/reports`, `/reports/csv`, `/audit`.
POST under event prefix: `/edit`, `/status`, `/guests/save`, `/guests/check-in`, `/guests/import`, `/groups`, `/team/add`, `/team/remove`, `/stations`, `/record`, `/payments/verify`, `/adjustments/request`, `/adjustments/review`, `/cash/open`, `/cash/close`, `/cash/handover`, `/cash/handover/review`, `/cash/variance/review`.
Directory POST actions also include `/guests/{id}/delete`, `/groups/{id}/rename`, `/groups/{id}/delete`, `/stations/{id}/rename`, and `/stations/{id}/delete`.
Platform GET `/admin`, `/admin/audit`; POST `/admin/users/create`, `/admin/users/{id}/status`, `/admin/users/{id}/name`.

## 8. Data model and integrity
Tables: app_user, wedding, event_member, guest_group, guest, station, cashier_shift, gift, payment, gift_item, adjustment, ledger_entry, cash_movement, handover, audit_log. Wedding 1:N guest/group/station/gift/member; guest 1:N gift; gift 1:N payment/item; payment 1:N ledger/adjustment; station 1:N shift; shift 1:N cash_movement/handover. Composite event foreign keys enforce event integrity in core financial relationships. Partial unique indexes protect open shifts and duplicate payment references; unique UUID keys prevent repeat gift submission; ledger and audit triggers prohibit update/delete. Each event's transactional write path locks its wedding row to serialize financial operations. This trades throughput for simpler consistency. A request key reused by the same actor returns the original gift; payload mismatch detection is not implemented.

## 9. UI/UX design
Brand: deep rose #9F1239, gold #C89A4B, cream, white, slate ink. Public website hero and feature cards; navigation and auth forms; clean admin sidebar and metrics; event tabs; responsive forms and tables; cashier large inputs and calculated preview; clear pending and confirmed states. Khmer labels for brand and key screens, English UI otherwise. Complete language switch/localized validation is deferred. Bootstrap CSS CDN with SRI and custom CSS; external Google Fonts optional. Print layout removes navigation and forms. Browser checks are mandatory before release.

## 10. Implementation plan and delivery gates
1. Environment: install JDK/Maven/PostgreSQL, import source, run Flyway and unit tests.
2. Foundation: verify registration, sessions, public pages, platform admin and event-level access.
3. Event/guests: exercise creation, groups, duplicates, import, staff and attendance.
4. Financial engine: test mixed currencies, bank references, pending/confirmed statuses, retries and ledger.
5. Cash operations: test separate cashiers, correction/refund, handover and variance approval.
6. Reporting: compare exports, printed receipts and net ledger totals; close and archive event.
7. Security: negative access tests, CSRF, password policies, database permissions, concurrency, backup/restore.
8. Pilot: simulated high-volume ceremony, then supervised real-world trial only after all gates pass.

## 11. Future roadmap
Invitation website/RSVP and QR check-in; cross-event gift history; budget, expenses and vendor management; custom permissions; true organization tenancy; account recovery/MFA; complete localization; native Excel/PDF; provider-approved bank integration; offline sync; internal cash transfers; notification system; SaaS subscription. See STATUS.md for precise gaps. The source is not a production-certified financial system.
