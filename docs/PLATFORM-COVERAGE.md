# Public platform, identity, administration and billing

The platform runs on the same Spring MVC application and PostgreSQL database as event operations. Migrations V20 through V24 add these services. Public content and plan prices start empty. A Super Admin publishes policy text and prices supplied by the operator.

## Operator configuration

| Variable | Behavior |
|---|---|
| APP_PUBLIC_ORIGIN, SMTP_HOST, SMTP_FROM | An HTTPS origin, mail host and sender enable account email. Delivery requires a real SMTP server supporting verified STARTTLS. SMTP_PORT defaults to 587. SMTP_USER and SMTP_PASSWORD are optional credentials. |
| APP_REQUIRE_VERIFIED_EMAIL | When true, clients must verify their email before signing in. Enable after configuring delivery and giving existing clients access to verification. |
| APP_DEV_MAIL_DIR | Development-only mailbox for the demo profile bound explicitly to 127.0.0.1. Use an existing private directory outside the application directory. Each message is a local file with an expiring link. The prod profile disables this adapter. |
| MFA_ENCRYPTION_KEY | Production requires the base64 encoding of 32 random secret bytes at startup. Maintain this key across restarts and protect a backup alongside the database restoration procedure. Rotating it requires a planned reenrollment or key migration. |
| APP_BACKUP_STATUS_PATH | Optional operator-owned backup job receipt. Grant the application read-only access. The properties are `completed_at` (UTC ISO-8601) and `sha256` (64 hexadecimal characters). The dashboard reports receipt metadata and never opens the archive. |
| APP_BACKUP_MAX_AGE_HOURS | Maximum age of a current receipt. Defaults to 24 hours, inclusive. Choose a threshold matching the deployment backup schedule. |
| MFA_REQUIRE_ADMIN | Enable mandatory privileged MFA in demo or development when testing an enrollment rollout. Production always enforces it for Admin and Super Admin. They reauthenticate to enroll and receive single-use recovery codes. |
| APP_MANUAL_BILLING | Defaults to false. Enable only after the operator authorizes statement-based billing and defines payment collection and receipts. A separate Super Admin must confirm the actual exact transfer before the workspace receives paid access. |
| app.pdf.chromium | Path to a supported installed Chromium executable for invoice and finance PDFs. The renderer also checks conventional Chrome and Edge locations. |

## Delivery policies

- Anonymous contact requests go to the platform support inbox. Names, email addresses and ticket messages stay inside administrative pages. Draft public content uses escaped plain text. Publishing terms, privacy policies and public notices requires a Super Admin.
- Only a published terms version requires acceptance. Registration stores the accepted version ID. Publication and approval of the operator’s legal text remain prerequisites for a live launch.
- Existing accounts stay enabled on upgrade. Self-service closure preserves the account and its historical references. Closure requires the current password and explicit confirmation. Platform staff, owners of any unarchived event or nonpersonal workspace, and staff with outstanding shifts cannot self-close. Owners with only archived weddings can close their accounts. The wedding, owner reference and historical audit remain intact.
- Email verification, reset, invitations and email changes use 30-minute single-use tokens. Only token digests persist in PostgreSQL. Password changes, resets, confirmed email changes and account disablement revoke sessions. HTTP sessions have a 30-minute idle limit and a 12-hour absolute lifetime.
- TOTP uses six-digit codes, a 30-second interval and a one-interval tolerance. PostgreSQL serializes challenges and records the last accepted step. Secrets use authenticated encryption bound to the user ID. Eight high-entropy recovery codes are displayed once and stored as digests.
- Billing is opt-in per workspace. Existing installations carry on without enrolling. The workspace owner reviews the exact version, amount, currency and limits before confirming. No plan renews or collects money automatically. Owners may schedule a change at a paid fixed term’s exact end date and withdraw it before it takes effect. The worker preserves the confirmed plan version and amount. A free change starts at the agreed time, while a positive-price change generates an open invoice and awaits independent verification. Free and single-event subscriptions can be cancelled immediately. Each workspace can redeem a single configured trial. Trial expiry creates no charge.
- A plan’s event limit applies to open events in its workspace. Guest and staff limits apply per event under preparation. Preparation exports use a rolling 30-day workspace count. PostgreSQL enforces these boundaries. Active ceremony operations, reconciliation, archived records and historical exports remain available. Each published plan needs a price, currency, duration, benefit text and explicit limits. Operators define promotion expiry, redemption cap, eligible plan and percentage.
- Only independently confirmed positive billing transfers contribute to platform revenue, grouped by original currency. A free plan or a trial records consent and an invoice at zero. Subscription transactions never create gift ledger entries. Tax treatment, refunds, automatic billing, external provider onboarding and external receipts require a business decision and further integration.

## Feature-level boundaries

| Features | Available workflow | Remaining condition |
|---|---|---|
| M01-F01, F02 | Responsive bilingual landing, feature guides, task help and searchable FAQ | Editorial updates for richer help topics |
| M01-F03 | Published version prices and limits, checkout capability shown within owning workspace | Operator publishes plans |
| M01-F04 | Validated anonymous intake, honeypot, bounded rate limit, internal queue | Rate counters are per application process |
| M01-F05 | Versioned policy publishing, per-language fallback, accepted version stored | Owner review and publication required |
| M01-F06 | English/Khmer template navigation, fields, actions, product messages, print screens, status labels and language selection on both public and private screens | Operator content requires published translations. Email and file exports have their own rendering paths. Native-language review and device UAT remain. |
| M01-F07 | Shared language attribute, description, responsive navigation, public sitemap | Full accessibility audit outstanding |
| M01-F08 | Escaped plain-text drafts, scoped publication and version history | No rich-text editor |
| M02-F01, F04 | Normalized CLIENT registration, optional phone, current-terms acceptance, CSRF forms and POST logout | Operator terms and mail policy |
| M02-F02, F05, F10 | Verification, reset, throttled requests, single-use digest, local development adapter, STARTTLS mail | Live mailbox deliverability requires installation evidence |
| M02-F03 | Role routing, disabled/pending checks, optional verified-client policy, session fixation protection; eligible query-free local GET pages resume after sign-in and an enrolled user's MFA challenge. A saved destination expires after ten minutes and is consumed once. | Queries, form submissions and public token links use the role's landing page |
| M02-F06 | Current-password check, Unicode character and BCrypt byte limits, common/repeated password and current-password reuse rejection, session/token revocation, private inbox notice and audit. Verified users who opt into email also receive a generic notification through the existing delivery queue. | External delivery needs configured SMTP and a verified mailbox |
| M02-F07 | Separate bounded account/IP windows, progressive failed-password cooldown from 5 seconds to 5 minutes, automatic expiry and clearing on success. Audit records password acceptance, credential rejection and successful MFA without submitted passwords or token values. | Throttling is per running instance. A deployment with several application instances needs a shared limiter |
| M02-F08 | Idle/absolute expiration, private session listing, per-session revocation and request-time session owner/role checks | Venue-specific HTTPS/cookie configuration |
| M02-F09 | TOTP enrollment after reauthentication, authenticated encryption, replay checks, one-use recovery and enforced admin challenge | Configure and back up key; operator recovery/key rotation procedures require rehearsal |
| M03-F01 | Display name, Khmer name, optional contact information and address | Registration and legacy phone numbers remain unverified until the account holder confirms a code. |
| M03-F02 | Verified email and phone changes require reauthentication. A successful phone change reserves the canonical number and revokes all sessions. [SMS relay and acceptance](PHONE-VERIFICATION.md) | The loopback relay passed acceptance. Production requires operator credentials and confirmed carrier delivery to a consenting handset. |
| M03-F03 | JPEG/PNG signature and dimension checks, server-side bounded resize, private same-user serving, replace/remove | Private avatar only |
| M03-F04 | Persisted locale and IANA timezone | Per-user date/number format, accessibility and complete channel preferences remain |
| M03-F05, F06 | Last login, verified status, MFA, session management, closure with historical retention and custody checks | Archived-only wedding ownership permits closure; unarchived wedding ownership blocks it. Workspace ownership can be transferred; event ownership reassignment needs a separate workflow. Anonymization and retention require an approved policy |
| M04-F01 | Name/email/role, enabled and lifecycle-state filters, selectable registration date/name/email sort, stable pagination, verified indicator and totals | Available |
| M04-F02 | Super Admin email invitation with random setup credential and single-use link, plus revocation of a pending invitation and its account tokens | Configure delivery |
| M04-F03 | Role-aware detail, separate profile/contact permission, name/Khmer name/phone/address edits and sanitized account activity; Super Admin can change eligible verified account roles | Self-service handles verified email changes |
| M04-F04, F05 | Pending, active, suspended and closed states, required suspension reason, protected Super Admin and open-shift checks | Administrative reopening of deactivated users is unavailable |
| M04-F06 | Select clients, review, atomic reauthorized execution, reason and per-account audit | Batch limited to 100 clients |
| M04-F07 | Separately delegable, sanitized directory export in CSV/XLSX; authorization checked before data generation and before response | Available |
| M45-F01 | Enabled and total users, daily registrations for seven Phnom Penh dates, workspace and event counts, state breakdown, active subscriptions and open support demand | Available |
| M45-F02, F03 | Protected account detail, role management, pending account invitation revocation and entity metadata directory; workspace and event owner contacts require a distinct grant | Event financial and guest records have separate event authorization |
| M45-F04 | Super Admin grant editor with five allowlisted permissions, exact grants/revocations and history, plus ceremony configuration | Broader custom workspace and event roles are tracked under M05 |
| M45-F05 | Open/in-progress/resolved support states, eligible administrator assignment/reassignment and internal notes | Available |
| M45-F06 | Active DB probe, migration version, notification backlog, mail configuration and read-only encrypted backup job receipt with completion time, age and stale/missing/error state | Configure the job receipt path and acceptable age for the deployment. Off-site restore and on-call response require operator verification |
| M45-F07 | Separate platform-audit read/export permissions, actor/action filters, matching row counts across all pages and CSV/XLSX exports of sanitized platform activity | Raw platform detail is restricted to Super Admin; exports omit free text and event activity |
| M45-F08 | Confirmed bilingual windows with start/end in Phnom Penh time, public notices, optional public-registration pause, cancellation and automatic expiry | Production infrastructure outages still require an operating procedure |
| M46-F01, F02 | Brand name, published contact, default language, per-user locale and timezone | Branding palette, logos, per-user format overrides and full settings inheritance remain |
| M46-F03, F04 | Ceremony types, operational event settings and versioned rates are managed in event modules | Full master dictionary and centralized currency/policy editor remain |
| M46-F05 | In-app notification worker and independent financial approval controls | General routing and channel/retention administration remain |
| M46-F06, F07 | Bounded private image handling, configured secrets, session/rate limits, approved privacy content | Administrator-controlled storage/retention policies and archive automation remain |
| M46-F08 | Immutable setting revisions with actor, timestamp, reset to default, platform audit | General history across every settings scope remains |
| M47-F01, F02, F03 | Authenticated/revocable sessions, scoped server checks, protected bootstrap, transaction and DB constraints, HTTPS security profile, CSP, escaped content | Deploy TLS, independent runtime/migration roles, monitor dependencies and review every installed integration |
| M47-F04 | Private account avatar, scoped event file subsystem, type/size/signature validation | No malware scanner connected |
| M47-F05, F06 | Existing backup/restore acceptance runner | Schedule encrypted backups, verify extended schema and measure deployment RPO/RTO |
| M47-F07 | Admin DB/migration/worker health and existing production checks | No integrated external operator paging or complete correlation IDs |
| M47-F08, F09 | Scoped exports, retained reference data, server-side idempotency in financial and billing workflows | Approved retention/anonymization process, outage rehearsal and emergency paper re-entry review remain |
| M48-F01 | Versioned owner-configured catalog, create/edit/withdraw drafts, publish/retire versions, prices and limits | Operator sets commercial values |
| M48-F02 | Transactional workspace event, preparation guest/staff/export limits, grandfathered active events | Enrolment is voluntary; no implicit plan chosen |
| M48-F03 | Explicit trial/paid consent, fixed terms, active/expired/cancelled status, overdue invoice indications, and consent to a future term | No recurring collection mandate |
| M48-F04 | Scoped numbered invoice with the immutable plan version on HTML and PDF, currency/amount/discount/status, scheduled effective date, verified transfer reference, downloadable PDF with Chromium and print fallback | Operator must approve tax and refund policy |
| M48-F05 | Opt-in independent manual verification, exact transfer amount/currency, unique payment/reference, isolated billing ledger | Authorized live provider, signed callback and external reconciliation integration remain |
| M48-F06 | Explicit preview showing original term end, version/price consent, scheduled change, independent withdrawal, idempotent application, no proration, preserved paid time and historical access | A paid change activates after the separately verified transfer |
| M48-F07 | One trial per workspace, expiry, plan eligibility, redemption count, concurrency-safe promotion reservation | No cross-account identity verification for trial abuse |
| M48-F08 | Confirmed platform receipts by original currency, outstanding invoices separately | Billing refund reporting awaits approved refund workflow |

## Verification

The final 13 December 2026 platform acceptance run completed in 70.38 seconds on PostgreSQL 18.4. All 26 Java tests passed with zero skips, failures or errors. The executable JAR used the restricted database role and passed 126 bilingual route/role combinations plus HTTP workflows for administrator grant revocation, pending invitation revocation, filtered audit totals, plan versions in invoices, editable plan drafts, scheduled changes after a synthetic verified payment, maintenance, backup status, shift custody acknowledgment, readiness and the existing public and private account flows. The test-only signed provider callback rehearsal used PostgreSQL and the existing financial verification path.

Super Admins use the account detail page to grant or revoke profile editing, owner contact visibility, account export, platform audit reading, and platform audit export independently. Only Super Admins can assign platform roles. Promotion requires a verified address, demotion removes delegated grants, and role changes revoke existing sessions and unused account tokens. The directory excludes credential material. Account activity views omit free-text audit details.

Maintenance windows use Phnom Penh time, require public notices in both languages, and expire according to database time. A Super Admin can pause public registration during a window. Sign-in, cashier, event, reconciliation and verification operations continue.

The scheduled billing worker rechecks workspace ownership, account status, the preceding subscription and billing configuration. Withdrawals, a changed owner, an archived workspace, or disabled manual billing for a pending paid change prevent settlement. Existing receipts and gift records remain available. Live provider settlement and callbacks require an approved contract, credentials, signing keys and provider reconciliation rules. Operators control manual verification, commercial prices, term lengths, promotion eligibility and tax/refund policy.

Run `python src/test/acceptance/platform.py` with `PG_BIN` set to a PostgreSQL binary directory, Maven and Java on PATH, and Python packages requests, beautifulsoup4 and pypdf. Set CHECK_RUNTIME_GRANTS=true and install psycopg2 to exercise the packaged website under its restricted database login. The runner creates an isolated local database, builds a copied source tree offline, runs the platform-specific JUnit tests, starts the executable JAR and exercises forms over HTTP. Invoice PDF verification also requires Chrome, Edge or configured Chromium. The runner leaves the application database untouched.

`PlatformWorkflowTest`, `RequestLimitsTest`, `SecondFactorTest` and `BillingWorkflowTest` exercise policy acceptance, permission boundaries, account recovery, support, identity preferences, exact billing totals and replay resistance. See the release status for actual commands and outcomes.


On 13 December 2026 the isolated platform runner passed nine JUnit cases with zero failures, errors or skips on PostgreSQL 18.4 and an executable Spring Boot JAR. HTTP checks passed for public routes, Khmer switching, registration role and terms enforcement, profile preferences, private avatar upload/removal, support intake and triage, admin settings, account exports, published plans, workspace plan consent, owner-only invoices, available Chromium PDF download and TOTP enrollment/login. Each fixture server and database shut down after the run. This run used synthetic records and a local development mailbox test. Live SMTP, billing providers and deployment alerting require installation evidence.

## Bilingual verification

The public website, authentication, account settings, dashboard, workspace, event, cashier, reception, planning, support, administration and HTML print/receipt templates use the English and Khmer message bundles. Translated labels on select controls preserve the original submitted codes. Names, addresses, recorded notes, configured plan descriptions and operator-published content retain their stored language. The invitation has its own private language switch. Switching the shared receipt language happens before entering the access code.

On 13 December 2026 the platform fixture passed 11 targeted Java tests and 126 rendered route, role and locale combinations. The HTTP checks compare input names and option values between English and Khmer, verify that a language switch returns to the cashier’s record screen, and submit an invalid cash amount to exercise Khmer server validation. The dashboard coverage includes the date filters, activity and financial estimates. The bundle test also scans literal Thymeleaf message references, rejects missing keys and checks English/Khmer key parity. Run it independently with `mvn -o test -Dtest=LocaleCoverageTest`.

Some administrative audit events preserve machine-readable action identifiers. Visual sign-off by Khmer-speaking staff, browser-native form prompt language, non-HTML email/export wording and translations of deployment/operator content have separate acceptance requirements. The automated checks exercise HTTP rendering and data contracts.
## Optional module entitlements

In Admin → Plans, the Super Admin selects invitations and RSVP, seating, planning (vendors, budgets, expenses and tasks), and private family history on an unpublished version. A version can include any combination, including none. Publishing a replacement version leaves each existing workspace on its previously accepted version until a confirmed change takes effect. Both the checkout preview and the current subscription page list the optional modules. The preview identifies editing rights the workspace would lose.

The selected version applies to new module changes during its active term or trial. Named entitlements end at expiry or effective cancellation. Workspaces without a subscription and plan versions without an explicit feature selection retain the earlier access policy. A new selection does not change existing event, guest, staff or export quotas. Venue gift recording, shifts and reconciliation retain their existing rules.

Users with the relevant record permissions can still view and export historical records. Staff can revoke invitation links, withdraw publication or payment instructions, and remove delivery consent. Recipients can opt out. Existing expense returns, request withdrawals and cancellations remain available to their authorized actors. These operations preserve a way to close existing obligations after a downgrade. Role and financial approvals continue to apply.

Run `python src/test/acceptance/plan_features.py` with `PG_BIN` set to the PostgreSQL binaries. It provisions an isolated database, runs the billing and entitlement tests, and exercises the plan editor, checkout, historical access and module writes through authenticated HTTP with the restricted runtime database role.

## Credential logging and disabled-cashier recovery

The dedicated PostgreSQL and HTTP fixture passed AT-046 and AT-058 on 13 December 2026 in 40.81 seconds. It runs through `src/test/acceptance/platform.py` with `CHECK_RUNTIME_GRANTS=true`, `SECURITY_RECOVERY_ONLY=true` and `PG_BIN` set to the PostgreSQL executable directory. The local verification log is `target/security-recovery-acceptance.log`.

For AT-046 the runtime role had no update permission on any audit or ledger column and no delete permission. Four attempted changes against actual gift-audit and posted ledger records were denied. The scan inspected the completed Spring process's stdout and stderr and all 31 platform, event and workspace audit rows in the fixture. It found none of the 45 distinct literal and URL-encoded credential or token probes, including passwords, receipt and recovery links/codes, session cookies, CSRF values and the authenticator seed. The private local mailbox contains the intended recovery email. External reverse-proxy, database-server and mail-provider logs require separate deployment checks.

For AT-058 the cashier opened a USD 4 float and recorded a USD 6 cash gift. The normal suspension form kept its open-shift safeguard. The fixture then seeded an already-suspended account while leaving the open shift and its existing session intact. The application denied both that session and a new login. A different event manager counted USD 10, and a finance member independently approved the recovery after the manager's self-approval attempt was denied. The closed shift retained its original cashier, named destination and zero variance. The original gift, posted USD 6 and gift-audit actor were preserved. Physical custody remains an onsite responsibility.
## Notification delivery and recovery

The same transaction that records a payment awaiting review enqueues its notice. Workers create one inbox entry per recipient and source, and one email delivery per opted-in notice. The local demonstration mailbox publishes a complete message using its stable delivery identifier. The message links to the signed-in inbox.

An unavailable adapter leaves the email job in `UNAVAILABLE` with no send attempt. Restoring the adapter resumes eligible work and respects quiet hours. A connection or other failure known to occur before dispatch retries after 30 seconds and then two minutes. A third failure enters `DEAD_LETTER`. An ambiguous result after SMTP submission, or an interrupted claim older than ten minutes, also enters `DEAD_LETTER`. The Super Admin can review the provider's delivery history and request a retry. The history page shows the cumulative attempt count and the next automatic retry. Each attempt can finish only its own claim.

The PostgreSQL rehearsal uses a local mailbox and records actual cash and independently verified bank postings. It covers an unavailable adapter, recovery, lost acknowledgment and concurrent work on the same logical delivery. SMTP may accept a message before the sender loses its acknowledgment. The deployment operator must verify provider credentials, outbound connectivity, receiving-mailbox delivery, provider-side status and alert routing in the deployed environment.
