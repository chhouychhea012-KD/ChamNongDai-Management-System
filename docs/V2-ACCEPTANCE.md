# V2 acceptance scenarios

The handout specifies 60 acceptance scenarios. The local release rehearsals and recorded focused checks exercise 56 and partially cover 4. Each partial row identifies the remaining evidence. The original 34 HTTP acceptance checks use a separate numbering scheme. [Release verification](RELEASE-VERIFICATION.md)

| Case | Scenario | Coverage | Evidence or remaining check |
|---|---|---|---|
| AT-001 | V1 database upgrade then clean install | Exercised | LegacyUpgradeTest and fresh Flyway install |
| AT-002 | Visitor browses site and directly requests event/admin pages | Exercised | Anonymous visitors opened the public pages. Direct requests for an existing event and the administration dashboard redirected to login without returning the event name. |
| AT-003 | Registration role tampering and duplicate email | Exercised | platform.py role tampering and workflow.py 1 |
| AT-004 | Login/logout/reset/session revocation | Exercised | The database accepted a fresh reset token once, rejected expired and reused tokens, and revoked the old sessions. The HTTP suite verified authentication, logout and CSRF enforcement. |
| AT-005 | Admin attempts protected account change | Exercised | workflow.py 4 |
| AT-006 | User from workspace A accesses B by ID, query, export or file | Exercised | planning.py workspace, export and private image authorization |
| AT-007 | Cashier attempts another cashier's gift detail/export | Exercised | A cashier could read their own gift. Another cashier’s gift detail returned 403, the original receipt download returned 404, and CSV, XLSX and PDF bulk exports returned 403. The shift receipt list paginated across all 125 of the cashier’s original gifts and denied the other cashier’s shift. |
| AT-008 | Receptionist loads guest directory/dashboard | Exercised | The reception view model omitted financial fields and chart data, and its dashboard query returned only the access count. The rendered event, dashboard and guest directory omitted currency values, the attendance CSV contained only operational columns and financial exports returned 403. |
| AT-009 | Invalid/incomplete wedding configuration | Exercised | ReadinessWorkflowTest and workflow.py 8 |
| AT-010 | Walk-in, duplicate guest name and same-phone warning | Exercised | Two separately named relatives with differently formatted versions of the same phone triggered review. A documented override retained both. Walk-in attendance and duplicate-name review also passed. |
| AT-011 | CSV/XLSX import with invalid rows and formula text | Exercised | GuestWorkbookTest, GuestOperationsTest and guest_portal.py |
| AT-012 | Guest attends without a gift and an absent guest gives | Exercised | workflow.py 11 checks two people present with zero gifts. DatabaseWorkflowTest creates guests at zero attendance and successfully records gifts without checking them in. |
| AT-013 | Invite token tampering/revocation and RSVP retry | Exercised | A changed personal token and a revoked token returned 404. Repeated RSVP created one response history entry and preserved the gift count. |
| AT-014 | Concurrent table assignment | Exercised | GuestOperationsTest concurrent seating |
| AT-015 | Open two shifts on same station simultaneously | Exercised | workflow.py concurrent shift openings |
| AT-016 | Cash gift without shift | Exercised | workflow.py 12 |
| AT-017 | USD50 + KHR100000 at rate4000 | Exercised | workflow.py 13 and PaperIntakeTest |
| AT-018 | Negative amount, excessive precision, invalid currency/FX | Exercised | RulesTest and workflow.py 16 |
| AT-019 | Mixed cash/digital gift | Exercised | workflow.py 17/18 |
| AT-020 | Pending digital verified twice concurrently | Exercised | SettlementScenarioTest verifies two simultaneous matching confirmations post once. |
| AT-021 | Same bank ref on same account | Exercised | DatabaseWorkflowTest bank reference scopes and workflow.py 15 |
| AT-022 | Same idempotency key, identical and altered payload | Exercised | DatabaseWorkflowTest gift request replay and workflow.py 14 |
| AT-023 | Transaction failure after gift insert before ledger | Exercised | SettlementScenarioTest forced a database rejection at the ledger insert and then the financial audit insert. The gift, payments, ledger and expected cash rolled back. Retrying the exact key posted once. |
| AT-024 | FX changes after gift receipt | Exercised | workflow.py 19 |
| AT-025 | Nonmonetary gift-only entry | Exercised | workflow.py item-only gift |
| AT-026 | Confirmed gift delete/ledger update attempt | Exercised | The owner could not delete a confirmed gift through HTTP. PostgreSQL rejected direct deletion of the gift and attempts to update or delete its ledger rows. The original records remained readable. |
| AT-027 | Requester tries own correction approval | Exercised | workflow.py 20 |
| AT-028 | USD100 receipt correction −50 | Exercised | SettlementScenarioTest corrects USD 100 to USD 50 and checks expected cash and absence of a refund. |
| AT-029 | Approved refund not executed | Exercised | DatabaseWorkflowTest separate refund authorization and execution |
| AT-030 | Concurrent partial refunds exceed remaining | Exercised | SettlementScenarioTest starts two concurrent USD 70 refund requests against USD 100; exactly one reserves funds. |
| AT-031 | USD500 internal handover | Exercised | DatabaseWorkflowTest internal transfer |
| AT-032 | Handover rejected/retried | Exercised | SettlementScenarioTest retries both declined and confirmed USD 500 handovers and verifies the shift balance. |
| AT-033 | Opening100 + receipts2000 − handover500 − refund50 | Exercised | SettlementScenarioTest verifies opening 100 + 2,000 − 500 − 50 = 1,550, counted 1,540. |
| AT-034 | USD shortage and KHR overage | Exercised | SettlementScenarioTest preserves USD −10 and KHR +40,000 as separate variances and completes independent review. |
| AT-035 | Close shift with pending cash operations | Exercised | workflow.py 23 |
| AT-036 | Approve/reject variance | Exercised | DatabaseWorkflowTest variance and recount history |
| AT-037 | Complete event while payment/shift pending | Exercised | A completion attempt with four open shifts failed, and the event overview showed four unclosed shifts and zero pending payments. A separate attempt with every shift closed and a payment outstanding also failed. |
| AT-038 | Complete valid event with no gifts | Exercised | SettlementScenarioTest independently reviews and finalizes a synthetic event with no gifts. |
| AT-039 | Archive then attempt ordinary mutation | Exercised | workflow.py 27 |
| AT-040 | Controlled amendment after completion | Exercised | DatabaseWorkflowTest post-close digital correction |
| AT-041 | Reprint receipt | Exercised | workflow.py 29 |
| AT-042 | Dashboard vs gift book vs CSV/XLSX/PDF | Exercised | The scoped dashboard, gift book, CSV, XLSX and native PDF agreed on USD 23.75 and KHR 20,000. Filtering the book and exports to BRIDE/CASH selected exactly two receipts with USD 10.75 and KHR 12,000. The workbook's FX equivalents matched. The native PDFs rendered the Khmer sample names, and reception could not access the exports. |
| AT-043 | Large report with 10k guests and 20k gifts | Exercised | LargeFinancialReportTest |
| AT-044 | File upload invalid signature/path traversal/oversize | Exercised | The private image form rejected a bad signature, conflicting MIME type, path-like filename and oversized upload. An authorized owner could retrieve a valid image after restore and reception was denied. |
| AT-045 | Untrusted HTML, query and spreadsheet strings | Exercised | A stored name containing an apostrophe, angle-bracket markup and an ampersand returned literally through parameterized search and escaped HTML. Oversized input was rejected. ReportExportTest and workflow.py verified text cells and escaped CSV spreadsheet values. |
| AT-046 | Audit/ledger mutation and secret logging check | Exercised | The restricted role could neither update nor delete audit and ledger rows. The application log and fixture audit rows contained none of 45 checked raw and URL-encoded credential and token values. The main suite also scanned the restored server and PostgreSQL logs for fixture passwords. |
| AT-047 | Restore backup to isolated DB | Exercised | run.py restores a consistent snapshot, compares every public table count, per-event/currency ledger totals and image hashes, then boots a separate executable against the restored database. Its owner downloaded the matching private attachment and reception received 403. |
| AT-048 | Notification worker redelivery | Exercised | NoticeRecoveryTest replays a committed payment outbox row, recovers from an acknowledgment lost after local delivery, and races two worker polls. The recipient receives one inbox notice, one logical email job and one local message. The original USD 5 ledger remains unchanged. |
| AT-049 | Historical gift and outgoing gift import | Exercised | planning.py imported outgoing and historical CSV records in a private family workspace. The repeated historical file kept one imported record and the active event ledger stayed empty. |
| AT-050 | Budget approved expense and actual partial payment | Exercised | The actual budget workbook returned USD 100 planned, USD 65 committed and USD 30 paid while the event gift ledger stayed empty. ExpenseCustodyTest separately verified the net payment and source-account balance after a supplier return. |
| AT-051 | Task dependencies, due dates and role checks | Exercised | planning.py prerequisite check, cycle rejection, schedule and access |
| AT-052 | No bank/provider credentials configured | Exercised | DatabaseWorkflowTest independent bank account matching; external provider disabled |
| AT-053 | Simulated verified provider callback replay | Partial | SimulatedProviderCallbackTest passed on PostgreSQL 18.4. A signed fixture callback produced one USD 7 posting and one matching bank statement across replay. Forgery, mismatched settlement fields and conflicting event reuse were rejected. The additional live integration rehearsal specified in the handout remains open. |
| AT-054 | Billing limit and callback retry | Partial | BillingWorkflowTest confirms entitlement and manual payment idempotency. Provider callback remains external. |
| AT-055 | Mobile/desktop/print and Khmer UI review | Partial | Browser and platform suites, including Khmer forms, responsive layouts and local PDF. Human venue sign-off remains. |
| AT-056 | Network failure/retry and emergency import | Exercised | workflow.py 33 and PaperIntakeTest reviewed paper fallback |
| AT-057 | 30 concurrent users on test event | Exercised | ConcurrentVenueTest starts 30 simultaneous cashiers, checks 30 receipts, ledger balance and 30 reconciled shifts, and times initial commits separately from same-key retries. See the release measurements. |
| AT-058 | Disabled account with open shift recovery | Exercised | The normal form blocked suspension of a cashier with an open shift. An already-suspended fixture cashier lost sign-in and session access. A manager counted USD 10 and independent finance closed the shift. The original cashier, audit actor and USD 6 ledger posting were preserved. |
| AT-059 | Report export permission revoked before download | Exercised | WorkspaceProductTest export grant revocation |
| AT-060 | Outbox/email/provider unavailable | Partial | NoticeRecoveryTest confirms that loss of the local mail adapter leaves confirmed cash and bank postings intact. It checks the unavailable state, timed retry after a failure before dispatch and reconciliation before retry after an uncertain send. Provider outage drills, operational alert routing and mailbox delivery still require the deployed provider. |
