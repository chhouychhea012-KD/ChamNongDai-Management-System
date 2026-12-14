# Full product implementation status

The delivery target is the [supplied v2 handout](PRODUCT-SPEC-v2.md). It contains **48 modules, 335 numbered requirements and 60 acceptance scenarios**. The earlier 34-case suite checks the core wedding workflow. Its pass count is separate from the v2 feature count. The original [MVP handout](MVP-HANDOUT.md) and [earlier verification report](STATUS.md) describe the earlier release.

The application includes working public, client, reception, cashier, finance, guest and administrative workflows. Feature-wide acceptance remains open in several modules. The [feature register](FEATURE-TRACEABILITY.md) maps each numbered requirement to its module, implementation and available evidence. Detailed qualifications are in the [platform](PLATFORM-COVERAGE.md), [guest](GUEST-COVERAGE.md) and [financial](FINANCIAL-COVERAGE.md) coverage reports.

The release implements features across all 48 areas. Of 335 numbered features, 319 have feature-level test evidence, 7 have implementation recorded, 5 are partially implemented or still need acceptance evidence, and 4 require an external payment provider. These counts describe individual requirements. Test suites and scenarios use separate counts.

## Module register

| Module | Working surface | Remaining qualification or dependency |
|---|---|---|
| M01 Public website | Home, features, FAQ, help, pricing, contact, versioned content and policies | Operator-approved plans, terms and privacy content are supplied during setup |
| M02 Authentication | Registration, form login, POST logout, verification, recovery, password change, throttling, TOTP and recovery codes | Actual SMTP and installation MFA encryption key require configuration |
| M03 Profile | Editable account information, preferences, private avatar, email change, session/security and account closure | See platform register for notification and retention conditions |
| M04 User directory | Admin filters, pagination, account invitations, eligible status changes, bulk lifecycle changes and CSV/XLSX export | Sensitive directory fields and exports require scoped administrative grants; see the platform coverage register |
| M05 Permissions | Protected built-in roles and event-specific read roles with grants, assignment, deactivation and immediate download checks | Custom roles currently extend viewer/family financial reading and export |
| M06 Workspaces | Personal/family/business spaces, automatic V1 owner migration, expiring and revocable token invitations bound to verified identities, accepted ownership transfer, private history and archive | The owner can promote and demote workspace members. Broader workspace branding and analytics require more coverage |
| M07 Dashboard | Role-aware cards/list, workspace/type/date filters, action links, scoped activity, upcoming milestones, original-currency totals, historical-rate estimates and calendar | Dashboard counts use the review inbox records, scoped to the selected events and reviewer |
| M08 Events | Scoped creation, ceremony profile and settings, copy setup/groups, full lifecycle, immutable closing history | Creation supports dates, address, contact, expected guests, read-only event code and optional group templates. Some ceremony profiles have additional fields |
| M09 Ceremony types | Six seeded bilingual types, Super Admin master data and typed extra fields with validated values | Bilingual groups can be configured and optionally copied during setup. Per-type module presets remain partial |
| M10 Couple and host | Separate wedding/host fields, Khmer names, family story, parents, private photos and side summaries | Public use of private fields requires explicit publication |
| M11 Readiness | Derived setup/staff checks, documented procedure attestation, score, READY invalidation and activation locks | Dated blocker assignments, versioned check results, activation reasons and grandfathered history are covered by readiness tests |
| M12 Event team | Verified account assignment, expiring staff codes, searchable team, staff station scheduling and immediate revocation | See financial register for outstanding custody policies |
| M13 Guests | Directory, guest profiles, duplicates, walk-ins, individual and bulk edits | See guest register |
| M14 Groups and relationships | Group operations, standard categories, relationships and summaries | See guest register |
| M15 Import/export | CSV/XLSX/TSV, scoped preview and commit, safe spreadsheet exports | See guest register for mapping and retention limits |
| M16 Invitations | Guest-specific revocable links, card preview, publication versions and QR | Opt-in guest email uses a configured SMTP channel; live delivery and venue testing are deployment checks |
| M17 RSVP | Guest and staff responses, deadline, party size, version history and dashboard | RSVP reminders and communication policies depend on opt-in |
| M18 Attendance | Manual and QR-assisted reception, walk-ins, counts, history and export | Hardware/venue scanner sign-off remains local |
| M19 Seating | Tables, bounded capacity, party placement, moves and printable seating | See guest register for visual editor and export coverage |
| M20 Gift entry | Mixed USD/KHR, cash/digital/item, independent attendance, idempotency, historical FX and transaction rollback | A receipt can include up to ten separate bank or QR transfers. The cashier can select a walk-in, preview cash and digital totals separately, and save the next gift. Venue staff must rehearse the paper fallback and devices |
| M21 Gift book | Real search, status, pagination, detail, original currency balances and cashier ownership | Financial filters are shared across the gift book and report formats; see the financial register for coverage |
| M22 Items | Structured categories, quantity, inventory and custody, optional estimates, private photos and change history | Units retain their historical snapshots. Valuations retain date and source. A named, eligible recipient must confirm each transfer or return. The former holder retains custody until acceptance |
| M23 Receipts | Immutable versions, superseded copies, bilingual print acknowledgments and expiring/revocable guest access codes | Native A4, A5, 58 mm and 80 mm receipt PDFs are tested. Actual venue printers require rehearsal |
| M24 Family history | Private contacts, explicit completed-gift linkage, historical records, CSV/XLSX import, reviewed alias link/split and source provenance | Matching is manual. The family book supports contact, date range, ceremony, currency and method filters and audited merge/split history |
| M25 Outgoing gifts | Private original-currency records, reminders, amount corrections, archive reasons and filtered workbook exports | Users can revise their own records with a reason and inspect prior versions. Reminders are one-time and user-initiated |
| M26 Payments | Scoped directory, evidence images, independently verified statement matching, rejection/refund history | Live bank evidence requires an actual statement and operator verification |
| M27 Currencies | USD/KHR precision, accepted currencies, reporting currency setting, immutable rate snapshots/history, ledger-based conversion | Scheduled event rates and history keep earlier payment snapshots. Broader settings inheritance remains partial |
| M28 Ledger | Append-only signed postings, source integrity, actor attribution, per-currency totals and final snapshots | Production recovery and anomaly alerting require installation evidence |
| M29 Banking | Verified masked receiving accounts, scoped references, statement capture and reconciliation | Live provider callbacks and dynamic KHQR require authorized access |
| M30 Stations | Create/rename, guarded removal, linked staff schedules, optional enforcement and station analytics | Station method controls and station summaries have dedicated tests; actual assignments and venue capacity require operator setup |
| M31 Shifts | Own open shift, expected/actual balances, counts and controlled abandoned-shift recovery | Opening floats record their source and custodian. Closing counts record the destination. Actual receipt by another named holder requires acknowledgment. Each shift links to its paginated original receipts, with cashier ownership enforced on the listing and each receipt |
| M32 Handover | Reserved balances, independent recipient/reviewer, paired internal postings and external custody | Actual custody confirmation is an operator action |
| M33 Reconciliation | Currency-specific count history, freeze, variance decisions, recounts and event closing snapshots | Denomination arithmetic, currency-specific variances and recounts are covered; production custody evidence requires installation sign-off |
| M34 Corrections/refunds | Signed corrections, voids, authorization/reservation, separate execution and uncertain-return review | Monetary revisions preserve their target version and attached payment evidence. Independent giver-identity amendments retain earlier gift receipts; broader amendment types remain limited |
| M35 Budget | Category/currency allocations, independently reviewed revisions, commitments, actual payments and over-budget exceptions | Inclusive effective periods govern budget review. A two-sheet workbook compares approved budgets, commitments, payments and separately reported gift income |
| M36 Expenses | Draft/submit/review/cancel, actual partial payments, verified supplier returns, invoice photos and filtered export | Supplier/date/status/category workbook filters and captured rates are available. Authorized custodians can pay from a named central cash account. Supplier returns credit the original account |
| M37 Vendors | Event directory, quotes, selection reason, private contract images, expenses and delivery confirmation | Authorized same-workspace vendor reuse, deposit terms and accepted delivery milestones are implemented. Vendor-level consolidated reports remain partial |
| M38 Tasks | Milestones, task editing and archival, checklists, dated assignments, progress, cycle checks, comments, evidence images and scoped calendar | Bulk maintenance and graphical Kanban interactions remain partial |
| M39 Approvals | Typed queues for payments, custody, corrections, refund execution, variances, recovery and financial amendments | A cross-event inbox filters eligible, submitted and decided records by type and date. Owners can configure sequential or parallel budget and expense reviews. Other request types use their own reviewer rules |
| M40 Notifications | Private inbox, archive/read state, assignment and review notifications, transactional outbox and family reminders | Verified opt-in SMTP, local-time quiet periods and dead-letter review are implemented. Adapter recovery, delayed retries and uncertain delivery reconciliation are tested. Live delivery and operational alerts need installation verification |
| M41 Analytics | Scoped financial and operational figures, method/side/station/cashier/time breakdown, Phnom Penh boundaries and attendance | Seven chart dimensions share scoped filters with the gift book and downloads. Attendance handles missing denominators. |
| M42 Reports | Original-currency CSV/XLSX/PDF, final snapshot, filtered private asynchronous workbooks with expiring downloads | Twenty operational reports include guests, vendors, payments, custody, station activity, expenses and earlier final snapshots. Synchronous PDFs enforce a row limit. |
| M43 Completion | Reconciliation gates, independent snapshot approval, archive and controlled post-close digital corrections | Exceptional changes are confined to supported amendment types |
| M44 Audit | Immutable event/platform entries, record history, correlation IDs on core event actions, actor/action/date filtering and cashier scope | See the M44 acceptance rows for structured records, historical gaps, anomaly coverage and operator retention decisions |
| M45 Admin | Platform metadata, real counts, directory, support queue, health, billing, content and audit | The health page reads the operator-provided backup status. Scheduled maintenance can pause new registrations; production routing and external alert delivery require installation sign-off |
| M46 Settings | Versioned branding and public logo, contrast-checked palettes, receipt and invitation layout snapshots, master data, bilingual ceremony types and scoped financial configuration | Complete precedence across every setting remains partial |
| M47 Operations | Least-privilege grants, secure production profile, migration/build tests, encrypted backup helper and restore rehearsal | Configure encrypted backup storage, keys, scheduler, incident alerts, actual TLS and recovery objectives |
| M48 Billing | Published plans, consent, trials, versioned invoice/PDF, promotions, enforced limits and independently verified manual payments | Named invitation, seating, planning and family-history features are checked when writing. Historical records remain available within the user’s existing permissions. Scheduled plan changes preserve an existing paid term. Live providers, tax and commercial refund policies require operator input |

## Operating and verification references

- [Build, configuration, migration and backup](DEPLOYMENT.md)
- [Business rules and operator workflow](BUSINESS-RULES.md)
- [Role boundaries](PERMISSION-MATRIX.md)
- [Database relationships and migration index](DATABASE-ERD.md)
- [MVC route inventory](ROUTES.md)
- [Release verification](RELEASE-VERIFICATION.md)
- [Cross-module acceptance scenarios](V2-ACCEPTANCE.md)

Keep test fixtures isolated. Retain a restorable backup before migrating a real installation. The checked-in development tools create disposable users, data and databases for repeatable tests.
