# Permission boundaries

| Actor | Allowed operations | Enforcement |
|---|---|---|
| Visitor | Browse published public content, submit support requests, register and request account recovery | Spring Security public allowlist, form validation and throttling |
| Guest | View a personal invitation and submit a bounded RSVP. Redeem an explicitly issued receipt code | Token digest lookup with expiry, revocation and record scope |
| Client | Use a personal workspace, create eligible workspaces, open assigned events | Enabled account and current event ownership or membership |
| Admin | Manage eligible client accounts and public support operations | Platform role, target checks and delegated grants for contact detail, sensitive exports and audit access |
| Super Admin | Manage eligible admins, platform settings, content, plans, support, administrative audit and metadata | Protected platform role, target-account guards and mandatory production MFA for both privileged roles |
| Workspace owner | Manage settings, invite members, delegate access to family history, initiate transfer, archive an eligible workspace and manage subscriptions | Workspace ownership, active workspace and consent where applicable |
| Workspace admin | Edit workspace profile and create events | Explicit workspace membership |
| Workspace member | List workspace and own assigned events. View private family history only with a grant | Current membership and family-history flag |
| Event owner | Manage the team and event, delegate read permissions, run financial workflows and complete/archive | Ownership, event locks, lifecycle checks and independent review |
| Event manager | Prepare the event, manage guests and planning, perform delegated financial actions | Event membership, lifecycle and independent review |
| Finance | Review digital payments, approve eligible requests, reconcile and access reports | Event membership and maker/checker rules |
| Cashier | Open own shift, receive gifts, see own records, submit counts and custody requests | Open shift, role, actor ownership and event state |
| Reception | Manage guest reception, attendance and seating | Event membership and guest-specific permissions |
| Viewer | Read permitted event information. Additional gift/report rights require explicit grants | Event-specific role and current grant checks |
| Family member | View limited event and assigned task information. Additional gift/report rights require explicit grants | Event-specific role and current grant checks |

The event owner can define read roles for family members and viewers with `gift.read.all`, `report.read` and `report.export`. Export depends on report access. Changing the built-in role clears a superseded delegated assignment. Each download checks current authorization. Cashier record ownership remains a separate control.

## Workspace invitations and team changes

The workspace owner chooses the intended email and role when issuing an invitation. The confirmation page displays a private code once for the owner to share. The application stores its SHA-256 digest. A signed-in recipient with the matching verified email enters the code in Workspaces to accept or decline. Each issuance lasts seven days. Reissuing replaces the code and starts a new seven-day period. Revocation, acceptance and decline close that invitation. A workspace owner can reissue outstanding invitations created before migration V75.

The owner can promote or demote an existing workspace member, manage the separate family-history permission, and remove workspace membership. Removing a member also cancels their pending ownership transfer. An event assignment is independent. The event owner can change an existing member's role on the Team page or remove their access, including read access after the event has closed. Both workflows record the actor and target. The next request from an existing session uses the current role.

An open shift must close before its cashier changes role or leaves. While an event is operating, a custodian must settle their account balance or transfer held items before losing the permissions needed to handle them. Unresolved cash handovers, outstanding closing-count receipts, proposed holders of counts under review, and pending item transfers also protect the named participants. Once staff resolve the outstanding work, the owner can proceed. Historical shifts, decisions and transactions retain the original actor.

The database scenarios run in `WorkspaceProductTest` and `ShiftCustodyTest`. The HTTP scenarios in `src/test/acceptance/workspace_members.py` exercise the owner, verified invitee and unrelated session through their normal forms.

Platform administration and workspace ownership confer no automatic right to an event’s private financial data. Administrative directories use metadata. A platform admin may participate separately as an explicitly assigned event member.

See the [route inventory](ROUTES.md), [feature matrix](FEATURE-TRACEABILITY.md) and the public, financial and guest coverage reports for additional conditions.

## Route and record checks

Spring checks event and workspace membership before binding form fields. Domain services perform the action-specific checks. Security tests enumerate Spring’s registered handlers, compare them with the route inventory, and exercise CSRF, anonymous requests, unrelated accounts and platform routes. The role workflow separately checks an active owner, viewer, general administrator and Super Admin through the catalog, assignment, grant preview and revocation screens.

A cashier can read their own gift and paginate through their original shift receipts. The receipt download and the shift listing hide unavailable records. Reception receives operational guest and attendance data. Its event and dashboard queries exclude financial amounts and exchange rates. Role-aware pages and authorized file downloads have additional browser and database coverage.
