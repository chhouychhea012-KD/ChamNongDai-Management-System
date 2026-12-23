# Guest QR Chamnongdai, Owner Dashboard and Memories: data map and manual test plan

Nothing here was run by the author. Run the checks yourself and record the results.

## Data map
| Screen | Route | Tables / views |
|---|---|---|
| Owner QR page | `/events/{event}/qr` | `gift_intake_link` (token stored as SHA-256 digest, shown once), `gift_declaration` |
| Guest page | `/give/{token}` | `gift_intake_link`, `wedding` (name, date only), writes `gift_declaration` |
| Dashboard | `/events/{event}/chamnongdai` | `gift`, `gift_financial_status`, `gift_declaration` |
| Manual record | `/events/{event}/record` | existing `FinanceService.record`; then `gift.giver_kind`, `gift_declaration.status/gift_id` |
| Memories (unchanged, owner only) | `/events/{event}/memories` | `event_memory` |

Migration `V130__guest_gift_intake.sql` adds `gift_intake_link`, `gift_declaration` and nullable `gift.giver_kind`.

## Rules in the design
- A guest submission is a declaration, not a payment. Only staff recording a gift through the normal workflow creates money records.
- USD and KHR are never added together.
- Guests see only the event name, couple and date. Regenerating the QR revokes the old link.
- Memories stay private to the owner; no change to access was made.

## Manual checks
1. Owner of a Ready/Active wedding opens QR code tab, creates a code (shown once), copies link.
2. Open the link in a private window (no login): page loads, mobile layout fits.
3. Submit New + USD 20. Confirmation shows a reference.
4. Submit the same form twice quickly: only one waiting record.
5. Amount `abc`, negative, empty name, bad phone: friendly errors, nothing saved.
6. KHR with decimals is rejected.
7. Switch language English/Khmer on the guest page: no `??key??`.
8. Regenerate the QR: old link now shows "not available"; new link works.
9. Revoke: link not available. A non-owner cannot open `/events/{event}/qr`.
10. Dashboard shows the waiting record; totals unchanged until a gift is recorded.
11. Click Record, save a gift: record leaves the queue, appears in the table as Guest QR with the chosen type.
12. Reload/resubmit the same record form: no duplicate gift.
13. Reject a waiting record (owner/manager): it leaves the queue; cashier has no reject button.
14. Filters: name, New/Return, source, status, date range, paging.
15. Memories: upload, view and delete still work for the owner; a non-owner gets no access.
16. Log in as a cashier and as SUPER_ADMIN: neither can open the owner dashboard of another wedding.

Automated: `mvn test "-Dtest=UiPresentationTest,LocaleCoverageTest"`; `SchemaCompatibilityTest` with `RUN_DB_TESTS=true`.
