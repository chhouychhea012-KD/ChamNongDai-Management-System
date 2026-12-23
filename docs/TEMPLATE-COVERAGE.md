# Website template and handler inventory

125 template files, 99 page templates, 26 shared fragments, 295 fragment inclusions, 299 forms, 727 method-and-path or asset references, 53 context-dependent references.

Every file below has a handler or an including template. A role or workflow state can gate access to its controls. The route checks match GET and POST separately; asset references resolve to bundled files. Context-dependent references include current-page filters, chart drill-downs, invitation QR images, and form targets supplied by the controller. The restricted-role HTTP and browser suites exercise the rendered destinations and mutations. The owner column records the controller or parent view that renders each file.

| Template | Kind | Rendered through | Forms | Method/path or asset references | Context-dependent |
|---|---|---|---:|---:|---:|
| [admin/account](../src/main/resources/templates/admin/account.html) | Page | `AdminController` | 4 | 7 | 0 |
| [admin/audit](../src/main/resources/templates/admin/audit.html) | Page | `AdminController` | 1 | 6 | 1 |
| [admin/billing](../src/main/resources/templates/admin/billing.html) | Page | `BillingController` | 3 | 4 | 0 |
| [admin/bulk](../src/main/resources/templates/admin/bulk.html) | Page | `AdminController` | 1 | 2 | 0 |
| [admin/ceremony-types](../src/main/resources/templates/admin/ceremony-types.html) | Page | `CeremonyController` | 5 | 6 | 0 |
| [admin/content](../src/main/resources/templates/admin/content.html) | Page | `AdminController` | 2 | 3 | 0 |
| [admin/directory](../src/main/resources/templates/admin/directory.html) | Page | `AdminController` | 1 | 3 | 1 |
| [admin/health](../src/main/resources/templates/admin/health.html) | Page | `AdminController` | 0 | 2 | 0 |
| [admin/index](../src/main/resources/templates/admin/index.html) | Page | `AdminController` | 5 | 10 | 1 |
| [admin/notice-deliveries](../src/main/resources/templates/admin/notice-deliveries.html) | Page | `NoticeSettingsController` | 1 | 2 | 0 |
| [admin/overview](../src/main/resources/templates/admin/overview.html) | Page | `AdminController` | 0 | 17 | 0 |
| [admin/plans](../src/main/resources/templates/admin/plans.html) | Page | `AdminController` | 3 | 5 | 0 |
| [admin/retention](../src/main/resources/templates/admin/retention.html) | Page | `ProfileRetentionController` | 1 | 2 | 0 |
| [admin/role-catalog](../src/main/resources/templates/admin/role-catalog.html) | Page | `RoleDirectoryController` | 1 | 2 | 1 |
| [admin/settings](../src/main/resources/templates/admin/settings.html) | Page | `AdminController` | 7 | 11 | 0 |
| [admin/support](../src/main/resources/templates/admin/support.html) | Page | `AdminController` | 1 | 4 | 1 |
| [admin/ticket](../src/main/resources/templates/admin/ticket.html) | Page | `AdminController` | 1 | 2 | 0 |
| [audit/anomalies](../src/main/resources/templates/audit/anomalies.html) | Page | `AuditEvidenceController` | 0 | 0 | 1 |
| [audit/detail](../src/main/resources/templates/audit/detail.html) | Page | `AuditEvidenceController` | 0 | 0 | 1 |
| [auth/login](../src/main/resources/templates/auth/login.html) | Page | `PublicController` | 1 | 3 | 0 |
| [auth/mfa](../src/main/resources/templates/auth/mfa.html) | Page | `SecondFactorController` | 3 | 4 | 0 |
| [auth/recovery](../src/main/resources/templates/auth/recovery.html) | Page | `PublicController` | 2 | 1 | 2 |
| [auth/register](../src/main/resources/templates/auth/register.html) | Page | `PublicController` | 1 | 3 | 0 |
| [dashboard/calendar](../src/main/resources/templates/dashboard/calendar.html) | Page | `CeremonyController` | 1 | 4 | 1 |
| [dashboard/index](../src/main/resources/templates/dashboard/index.html) | Page | `DashboardController` | 2 | 17 | 0 |
| [dashboard/new-event](../src/main/resources/templates/dashboard/new-event.html) | Page | `DashboardController` | 1 | 1 | 0 |
| [dashboard/notice-settings](../src/main/resources/templates/dashboard/notice-settings.html) | Page | `NoticeSettingsController` | 1 | 2 | 0 |
| [dashboard/notifications](../src/main/resources/templates/dashboard/notifications.html) | Page | `NotificationController` | 3 | 8 | 0 |
| [dashboard/phone](../src/main/resources/templates/dashboard/phone.html) | Page | `PhoneChangeController` | 2 | 3 | 0 |
| [dashboard/profile](../src/main/resources/templates/dashboard/profile.html) | Page | `DashboardController` | 8 | 13 | 0 |
| [dashboard/review-detail](../src/main/resources/templates/dashboard/review-detail.html) | Page | `ReviewInboxController` | 5 | 8 | 1 |
| [dashboard/reviews](../src/main/resources/templates/dashboard/reviews.html) | Page | `ReviewInboxController` | 1 | 5 | 1 |
| [error/400](../src/main/resources/templates/error/400.html) | Page | `ViewAdvice` | 0 | 1 | 0 |
| [error/403](../src/main/resources/templates/error/403.html) | Page | `ViewAdvice` | 0 | 1 | 0 |
| [error/404](../src/main/resources/templates/error/404.html) | Page | Spring Boot HTTP error resolution | 0 | 1 | 0 |
| [error/500](../src/main/resources/templates/error/500.html) | Page | Spring Boot HTTP error resolution | 0 | 1 | 0 |
| [event/analytics](../src/main/resources/templates/event/analytics.html) | Page | `AnalyticsController` | 1 | 1 | 4 |
| [event/approvals](../src/main/resources/templates/event/approvals.html) | Page | `EventController` | 7 | 11 | 0 |
| [event/attendance](../src/main/resources/templates/event/attendance.html) | Page | `GuestOperationsController` | 2 | 5 | 1 |
| [event/audit](../src/main/resources/templates/event/audit.html) | Page | `EventAuditController` | 1 | 5 | 1 |
| [event/bank-qr](../src/main/resources/templates/event/bank-qr.html) | Page | `BankQrController` | 4 | 6 | 0 |
| [event/bank](../src/main/resources/templates/event/bank.html) | Page | `EventController` | 4 | 8 | 0 |
| [event/cash-history](../src/main/resources/templates/event/cash-history.html) | Page | `CashHistoryController` | 1 | 2 | 1 |
| [event/cash](../src/main/resources/templates/event/cash.html) | Page | `EventController` | 8 | 13 | 0 |
| [event/chamnongdai](../src/main/resources/templates/event/chamnongdai.html) | Page | `ChamnongdaiController` | 3 | 12 | 0 |
| [event/decision-policies](../src/main/resources/templates/event/decision-policies.html) | Page | `DecisionPolicyController` | 1 | 2 | 0 |
| [event/digital-entry](../src/main/resources/templates/event/digital-entry.html) | Fragment | Included by `event/record` | 0 | 0 | 0 |
| [event/expense-search](../src/main/resources/templates/event/expense-search.html) | Page | `PlanningController` | 0 | 2 | 0 |
| [event/export-jobs](../src/main/resources/templates/event/export-jobs.html) | Page | `ExportJobController` | 1 | 4 | 0 |
| [event/files](../src/main/resources/templates/event/files.html) | Page | `PrivateImageController` | 2 | 5 | 0 |
| [event/gift-detail](../src/main/resources/templates/event/gift-detail.html) | Page | `EventController` | 9 | 11 | 0 |
| [event/gifts](../src/main/resources/templates/event/gifts.html) | Page | `EventController` | 1 | 4 | 3 |
| [event/group-preview](../src/main/resources/templates/event/group-preview.html) | Page | `GuestOperationsController` | 1 | 2 | 0 |
| [event/groups](../src/main/resources/templates/event/groups.html) | Page | `GuestOperationsController` | 3 | 4 | 0 |
| [event/guest-detail](../src/main/resources/templates/event/guest-detail.html) | Page | `GuestOperationsController` | 1 | 3 | 0 |
| [event/guest-import](../src/main/resources/templates/event/guest-import.html) | Page | `GuestOperationsController` | 2 | 7 | 0 |
| [event/guests](../src/main/resources/templates/event/guests.html) | Page | `EventController` | 10 | 19 | 0 |
| [event/handover-receipt](../src/main/resources/templates/event/handover-receipt.html) | Page | `CashHistoryController` | 0 | 1 | 0 |
| [event/invitations](../src/main/resources/templates/event/invitations.html) | Page | `GuestOperationsController` | 11 | 16 | 3 |
| [event/item-custody](../src/main/resources/templates/event/item-custody.html) | Page | `ItemController` | 5 | 7 | 2 |
| [event/item-transfer-form](../src/main/resources/templates/event/item-transfer-form.html) | Fragment | Included by `event/item-custody` | 1 | 1 | 0 |
| [event/items](../src/main/resources/templates/event/items.html) | Page | `ItemController` | 4 | 9 | 1 |
| [event/journal](../src/main/resources/templates/event/journal.html) | Page | `EventController` | 1 | 2 | 3 |
| [event/memories](../src/main/resources/templates/event/memories.html) | Page | `MemoryController` | 3 | 10 | 0 |
| [event/overview](../src/main/resources/templates/event/overview.html) | Page | `EventController` | 5 | 11 | 0 |
| [event/paper-intake](../src/main/resources/templates/event/paper-intake.html) | Page | `PaperIntakeController` | 3 | 5 | 0 |
| [event/payments](../src/main/resources/templates/event/payments.html) | Page | `PaymentController` | 1 | 3 | 0 |
| [event/planning-reviews](../src/main/resources/templates/event/planning-reviews.html) | Fragment | Included by `event/planning` | 2 | 2 | 0 |
| [event/planning](../src/main/resources/templates/event/planning.html) | Page | `PlanningController` | 19 | 24 | 0 |
| [event/qr](../src/main/resources/templates/event/qr.html) | Page | `GuestIntakeController` | 0 | 2 | 0 |
| [event/rates](../src/main/resources/templates/event/rates.html) | Page | `EventController` | 3 | 2 | 1 |
| [event/receipt](../src/main/resources/templates/event/receipt.html) | Page | `EventController` | 1 | 2 | 0 |
| [event/record](../src/main/resources/templates/event/record.html) | Page | `GiftCaptureController` | 3 | 7 | 0 |
| [event/report-catalog](../src/main/resources/templates/event/report-catalog.html) | Page | `OperationsReportController` | 1 | 10 | 0 |
| [event/reports](../src/main/resources/templates/event/reports.html) | Page | `EventController` | 3 | 9 | 4 |
| [event/roles](../src/main/resources/templates/event/roles.html) | Page | `EventRoleController` | 6 | 7 | 0 |
| [event/seating-print](../src/main/resources/templates/event/seating-print.html) | Page | `GuestOperationsController` | 0 | 3 | 0 |
| [event/seating](../src/main/resources/templates/event/seating.html) | Page | `GuestOperationsController` | 5 | 8 | 1 |
| [event/setup](../src/main/resources/templates/event/setup.html) | Page | `CeremonyController` | 6 | 9 | 0 |
| [event/shift-receipts](../src/main/resources/templates/event/shift-receipts.html) | Page | `ShiftReceiptController` | 0 | 4 | 0 |
| [event/station-form](../src/main/resources/templates/event/station-form.html) | Fragment | Included by `event/stations` | 1 | 1 | 0 |
| [event/stations](../src/main/resources/templates/event/stations.html) | Page | `EventController` | 2 | 0 | 2 |
| [event/tasks](../src/main/resources/templates/event/tasks.html) | Page | `PlanningController` | 9 | 11 | 0 |
| [event/team](../src/main/resources/templates/event/team.html) | Page | `EventController` | 10 | 14 | 1 |
| [fragments/adjustment](../src/main/resources/templates/fragments/adjustment.html) | Fragment | Included by `event/approvals`, `event/gift-detail` | 0 | 2 | 0 |
| [fragments/admin-icon](../src/main/resources/templates/fragments/admin-icon.html) | Fragment | Included by `admin/overview`, `fragments/super-admin` | 0 | 0 | 0 |
| [fragments/admin-sidebar](../src/main/resources/templates/fragments/admin-sidebar.html) | Fragment | Included by `fragments/layout` | 0 | 16 | 0 |
| [fragments/alerts](../src/main/resources/templates/fragments/alerts.html) | Fragment | Included by `fragments/auth-layout`, `fragments/layout` | 0 | 0 | 0 |
| [fragments/auth-layout](../src/main/resources/templates/fragments/auth-layout.html) | Fragment | Included by `auth/login`, `auth/mfa`, `auth/recovery`, `auth/register` | 1 | 13 | 0 |
| [fragments/event-nav](../src/main/resources/templates/fragments/event-nav.html) | Fragment | Included by `event/approvals`, `event/audit`, `event/bank`, `event/cash` and 14 more views | 0 | 1 | 0 |
| [fragments/footer](../src/main/resources/templates/fragments/footer.html) | Fragment | Included by `fragments/layout` | 0 | 7 | 0 |
| [fragments/gift-filters](../src/main/resources/templates/fragments/gift-filters.html) | Fragment | Included by `event/analytics`, `event/export-jobs`, `event/gifts`, `event/reports` | 0 | 0 | 0 |
| [fragments/header](../src/main/resources/templates/fragments/header.html) | Fragment | Included by `fragments/layout` | 2 | 11 | 0 |
| [fragments/layout](../src/main/resources/templates/fragments/layout.html) | Fragment | Included by `admin/account`, `admin/audit`, `admin/billing`, `admin/bulk` and 87 more views | 0 | 16 | 0 |
| [fragments/nav-icons](../src/main/resources/templates/fragments/nav-icons.html) | Fragment | Included by `dashboard/index`, `event/attendance`, `event/planning`, `event/seating` and 3 more views | 0 | 0 | 0 |
| [fragments/presentation](../src/main/resources/templates/fragments/presentation.html) | Fragment | Included by `dashboard/profile` | 1 | 1 | 0 |
| [fragments/qr-panel](../src/main/resources/templates/fragments/qr-panel.html) | Fragment | Included by `event/chamnongdai`, `event/qr` | 2 | 2 | 3 |
| [fragments/quick-actions](../src/main/resources/templates/fragments/quick-actions.html) | Fragment | Included by `dashboard/index`, `event/overview` | 0 | 3 | 0 |
| [fragments/readiness](../src/main/resources/templates/fragments/readiness.html) | Fragment | Included by `event/overview` | 1 | 5 | 1 |
| [fragments/shift-custody](../src/main/resources/templates/fragments/shift-custody.html) | Fragment | Included by `event/cash` | 2 | 2 | 0 |
| [fragments/sidebar](../src/main/resources/templates/fragments/sidebar.html) | Fragment | Included by `fragments/layout` | 3 | 49 | 0 |
| [fragments/super-admin](../src/main/resources/templates/fragments/super-admin.html) | Fragment | Included by `fragments/layout` | 3 | 24 | 0 |
| [fragments/task-schedule](../src/main/resources/templates/fragments/task-schedule.html) | Fragment | Included by `event/tasks` | 3 | 5 | 1 |
| [fragments/transfer-replacement](../src/main/resources/templates/fragments/transfer-replacement.html) | Fragment | Included by `event/gift-detail` | 1 | 1 | 0 |
| [fragments/wedding-icon](../src/main/resources/templates/fragments/wedding-icon.html) | Fragment | Included by `public/home` | 0 | 0 | 0 |
| [fragments/workspace-brand](../src/main/resources/templates/fragments/workspace-brand.html) | Fragment | Included by `workspace/detail` | 1 | 2 | 0 |
| [public/about](../src/main/resources/templates/public/about.html) | Page | `PublicController` | 0 | 3 | 0 |
| [public/contact](../src/main/resources/templates/public/contact.html) | Page | `PublicController` | 1 | 1 | 0 |
| [public/give-pay](../src/main/resources/templates/public/give-pay.html) | Page | `GuestPaymentController` | 0 | 3 | 1 |
| [public/give](../src/main/resources/templates/public/give.html) | Page | `GuestIntakeController` | 3 | 6 | 0 |
| [public/home](../src/main/resources/templates/public/home.html) | Page | `PublicController` | 0 | 9 | 0 |
| [public/invitation](../src/main/resources/templates/public/invitation.html) | Page | `InvitationController` | 4 | 9 | 1 |
| [public/page](../src/main/resources/templates/public/page.html) | Page | `PublicController` | 1 | 5 | 1 |
| [public/pricing](../src/main/resources/templates/public/pricing.html) | Page | `PublicController` | 0 | 3 | 0 |
| [public/shared-receipt](../src/main/resources/templates/public/shared-receipt.html) | Page | `ReceiptShareController` | 2 | 3 | 0 |
| [settings/master](../src/main/resources/templates/settings/master.html) | Page | `ScopedSettingsController` | 1 | 1 | 0 |
| [settings/preferences](../src/main/resources/templates/settings/preferences.html) | Page | `ScopedSettingsController` | 5 | 5 | 2 |
| [workspace/billing](../src/main/resources/templates/workspace/billing.html) | Page | `BillingController` | 2 | 4 | 0 |
| [workspace/detail](../src/main/resources/templates/workspace/detail.html) | Page | `WorkspaceController` | 8 | 16 | 0 |
| [workspace/history-versions](../src/main/resources/templates/workspace/history-versions.html) | Page | `FamilyHistoryController` | 0 | 1 | 0 |
| [workspace/history](../src/main/resources/templates/workspace/history.html) | Page | `FamilyHistoryController` | 11 | 15 | 3 |
| [workspace/index](../src/main/resources/templates/workspace/index.html) | Page | `WorkspaceController` | 2 | 4 | 0 |
| [workspace/invoice](../src/main/resources/templates/workspace/invoice.html) | Page | `BillingController` | 1 | 3 | 0 |
| [workspace/quote](../src/main/resources/templates/workspace/quote.html) | Page | `BillingController` | 2 | 4 | 0 |
| [workspace/roles](../src/main/resources/templates/workspace/roles.html) | Page | `RoleDirectoryController` | 1 | 2 | 0 |
