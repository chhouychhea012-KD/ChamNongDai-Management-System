# Complete application route map

Generated from `docs/ROUTES.md`. The role column is derived from the access text and is a summary only; the Access column is authoritative, and the real rules are in `SecurityConfig` and `Access`/`TenantRouteGuard`. No route was requested in a browser.

Navigation placement (which menu links to which route) is documented by hand in the sidebars: `fragments/sidebar.html`, `fragments/admin-sidebar.html`, `fragments/event-nav.html`, `fragments/header.html` and `fragments/footer.html`.

Total routes listed: 378

## Home

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/` | PublicController | Public |

## /about

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/about` | PublicController | Public |

## /account

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/account/security` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/account/phone` | PhoneChangeController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/account/phone/request` | PhoneChangeController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/account/phone/confirm` | PhoneChangeController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/account/mfa` | SecondFactorController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/account/mfa/begin` | SecondFactorController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/account/mfa/enroll` | SecondFactorController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/account/mfa/challenge` | SecondFactorController | Signed-in account and operation permission |

## /admin

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| ADMIN, SUPER_ADMIN | GET | `/admin` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/create` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/support` | AdminController | Platform administrator |
| SUPER_ADMIN | GET | `/admin/settings` | AdminController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings/maintenance` | AdminController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings/maintenance/{id}/cancel` | AdminController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings` | AdminController | Super Administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/health` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/support/{id}` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/support/{id}` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/content` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/content` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/content/{id}/publish` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/plans` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/plans` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/plans/{id}/publish` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/directory` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/name` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/status` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/audit` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/bulk/preview` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/bulk/apply` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/users/export/{format}` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/audit/export/{format}` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/users/{id:\d+}` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/profile` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/invitation/revoke` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/role` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/users/{id}/grants` | AdminController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/audit/entries/{id}` | AuditEvidenceController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/audit/anomalies` | AuditEvidenceController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/billing` | BillingController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/billing/{invoice}/verify` | BillingController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/billing/refunds` | BillingController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/billing/promotions` | BillingController | Platform administrator |
| SUPER_ADMIN | POST | `/admin/settings/logo` | BrandingController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings/logo/reset` | BrandingController | Super Administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/ceremony-types` | CeremonyController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/ceremony-types/groups` | CeremonyController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/ceremony-types/template` | CeremonyController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/ceremony-types/fields` | CeremonyController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/ceremony-types` | CeremonyController | Platform administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/notification-deliveries` | NoticeSettingsController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/notification-deliveries/retry` | NoticeSettingsController | Platform administrator |
| SUPER_ADMIN | GET | `/admin/settings/retention` | ProfileRetentionController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings/retention/{id}` | ProfileRetentionController | Super Administrator |
| SUPER_ADMIN | GET | `/admin/roles` | RoleDirectoryController | Super Administrator |
| SUPER_ADMIN | GET | `/admin/permissions` | RoleDirectoryController | Super Administrator |
| SUPER_ADMIN | GET | `/admin/settings/preferences` | ScopedSettingsController | Super Administrator |
| SUPER_ADMIN | POST | `/admin/settings/preferences` | ScopedSettingsController | Super Administrator |
| ADMIN, SUPER_ADMIN | GET | `/admin/master-data` | ScopedSettingsController | Platform administrator |
| ADMIN, SUPER_ADMIN | POST | `/admin/master-data` | ScopedSettingsController | Platform administrator |

## /calendar

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/calendar` | CeremonyController | Signed-in account and operation permission |

## /contact

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/contact` | PublicController | Public |
| Public | POST | `/contact` | PublicController | Public |

## /dashboard

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/dashboard` | DashboardController | Signed-in account and operation permission |

## /events

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/events/{event}/memories` | MemoryController | Current event owner |
| Signed-in (see Access) | POST | `/events/{event}/memories` | MemoryController | Current event owner, CSRF, media and quota validation |
| Signed-in (see Access) | GET | `/events/{event}/memories/{id}/media` | MemoryController | Current event owner; event-scoped metadata lookup |
| Signed-in (see Access) | POST | `/events/{event}/memories/{id}/caption` | MemoryController | Current event owner, CSRF, current version |
| Signed-in (see Access) | POST | `/events/{event}/memories/{id}/remove` | MemoryController | Current event owner, CSRF, current version |
| Signed-in (see Access) | GET | `/events/{event}/analytics` | AnalyticsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/audit/entries/{id}` | AuditEvidenceController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/audit/anomalies` | AuditEvidenceController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/bank/qr` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/qr` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/qr/{id}/review` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/qr/{id}/publish` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/qr/withdraw` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/bank/qr/{id}/image` | BankQrController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/cash/history` | CashHistoryController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/cash/history/workbook` | CashHistoryController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/cash/history/handover/{id}` | CashHistoryController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/setup/fields` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/setup` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/setup/settings` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/setup/profile` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/setup/schedule` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/setup/schedule/remove` | CeremonyController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/new` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/events` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/events/{id}/duplicate` | DashboardController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/approvals/policies` | DecisionPolicyController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/approvals/policies` | DecisionPolicyController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/audit` | EventAuditController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/audit/workbook` | EventAuditController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/readiness/tasks` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/readiness` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/edit` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/status` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/save` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/check-in` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/{guest}/archive` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/import` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/groups` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/stations/manage` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/stations/save` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/rates` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/rates` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/rates/{rate}/cancel` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/team` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/ownership` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/ownership/{transfer}` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/add` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/{user}/role` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/remove` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/stations` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/{id}/delete` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/groups/{id}/rename` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/groups/{id}/delete` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/stations/{id}/rename` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/stations/{id}/delete` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/gifts` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/gifts/{gift}` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/payments/verify` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/payments/{payment}/replace` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/request` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/revise` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/cash` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/open` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/close` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/count-notes` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/counts/{count}/receive` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/counts/{count}/retain` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/recovery` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/recovery/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/identity/request` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/identity/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/cancel` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/flag` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/resolve` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/amendments/request` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/amendments/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/handover` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/accounts` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/handover/cancel` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/handover/acknowledge` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/handover/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/cash/variance/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/approvals` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/gifts/{gift}/receipts/{version}` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/gifts/{gift}/receipts/{version}/download` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/adjustments/execute` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/reports/review` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/bank/reconciliation.xlsx` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/bank` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/accounts` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/accounts/{id}/verify` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/accounts/{id}/disable` | EventController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/bank/statement` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/payments` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/ledger` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/csv` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/xlsx` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/pdf` | EventController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/roles` | EventRoleController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/roles` | EventRoleController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/roles/copy` | EventRoleController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/roles/assign` | EventRoleController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/roles/deactivate` | EventRoleController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/exports` | ExportJobController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/reports/exports` | ExportJobController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/exports/{key}` | ExportJobController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/record` | GiftCaptureController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/record/guest` | GiftCaptureController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/record` | GiftCaptureController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/attendance` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/attendance/export` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/attendance/walk-in` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/attendance/scan` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/{guest:[0-9]+}` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/{guest}/details` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/groups/preview` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/groups/preview` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/groups/commit` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/groups` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/relationships` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/relationships` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/groups/defaults` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/groups/{id}/settings` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/invitations` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/rsvp` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/draft` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/publish` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/payment-instructions` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/payment-instructions/withdraw` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/unpublish` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/{guest}/share` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/{guest}/telegram` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/{guest}/consent` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/{guest}/send` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/invitations/{guest}/revoke` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/rsvp/{guest}/update` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/seating` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/tables` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/seating/print` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/seating/export.xlsx` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/seating/export` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tables` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tables/{table}/remove` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/seating/assign` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/import` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/import/preview` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/guests/import/commit` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/import/template` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/import/{job}/errors` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/import/template.xlsx` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/export.xlsx` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/guests/export` | GuestOperationsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/items` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/items/custody` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/items/custody` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/items/custody/{id}` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/items/categories` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/items` | ItemController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/catalog` | OperationsReportController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/reports/catalog/workbook` | OperationsReportController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/paper-intake` | PaperIntakeController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/paper-intake` | PaperIntakeController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/paper-intake/{id}/review` | PaperIntakeController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/paper-intake/{id}/post` | PaperIntakeController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/planning` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/tasks` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/milestones/{id}/schedule` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/milestones/{id}/complete` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/vendors` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/category` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/policy` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/vendors/reuse` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes/{quote}/expense` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes/{quote}/contract` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes/{quote}/deliverables` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/budgets` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/expenses` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/planning/budget-workbook` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/planning/expenses` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/planning/export` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/expenses/state` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/returns` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/payments` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes/select` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/quotes/accept` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/milestones` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/comment` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/review` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/review-policy` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/planning/review-withdrawal` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/{task}/edit` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/{task}/archive` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/{task}/checklist` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/milestones/{id}` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/tasks/status` | PlanningController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/files/{kind}/{target}` | PrivateImageController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/files/{kind}/{target}` | PrivateImageController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/files/{kind}/{target}/remove` | PrivateImageController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/files/image/{id}` | PrivateImageController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/gifts/{gift}/share` | ReceiptShareController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/gifts/{gift}/share/revoke` | ReceiptShareController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/team/roles` | RoleDirectoryController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/settings` | ScopedSettingsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/settings` | ScopedSettingsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/settings/presets` | ScopedSettingsController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/settings/financial` | ScopedSettingsController | Event membership and operation permission |
| Signed-in (see Access) | GET | `/events/{event}/cash/shifts/{shift}/receipts` | ShiftReceiptController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/invite` | StaffInvitationController | Event membership and operation permission |
| Signed-in (see Access) | POST | `/events/{event}/team/invitations/revoke` | StaffInvitationController | Event membership and operation permission |

## /faq

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/faq` | PublicController | Public |

## /features

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/features` | PublicController | Public |

## /forgot-password

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/forgot-password` | PublicController | Public |
| Public | POST | `/forgot-password` | PublicController | Public |

## /help

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/help` | PublicController | Public |

## /images

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/images/platform-logo` | BrandingController | Public published logo |

## /invite

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/invite/{token}/payment-qr` | BankQrController | Invitation token |
| Public | POST | `/invite/{token}/language` | InvitationController | Invitation token |
| Public | GET | `/invite/{token}` | InvitationController | Invitation token |
| Public | GET | `/invite/{token}/media/{image}` | InvitationController | Invitation token |
| Public | POST | `/invite/{token}/received` | InvitationController | Invitation token |
| Public | POST | `/invite/{token}/unsubscribe` | InvitationController | Invitation token |
| Public | POST | `/invite/{token}/rsvp` | InvitationController | Invitation token |

## /language

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | POST | `/language` | PublicController | Public |

## /login

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | POST | `/login` | SecurityConfig | Credentials |
| Public | GET | `/login` | PublicController | Public |

## /logout

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | POST | `/logout` | SecurityConfig | Session logout |

## /notifications

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/notifications/preferences` | NoticeSettingsController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/notifications/preferences` | NoticeSettingsController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/notifications/channels` | NotificationController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/notifications/channels/{id}/revoke` | NotificationController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/notifications` | NotificationController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/notifications/{id}` | NotificationController | Signed-in account and operation permission |

## /pricing

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/pricing` | PublicController | Public |

## /privacy-policy

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/privacy-policy` | PublicController | Public |

## /profile

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | POST | `/profile` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/password` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/profile` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/email` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/close` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/avatar` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/profile/avatar` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/avatar/remove` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/preferences` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/presentation` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/sessions/{key}/revoke` | DashboardController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/profile/settings` | ScopedSettingsController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/profile/settings` | ScopedSettingsController | Signed-in account and operation permission |

## /register

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/register` | PublicController | Public |
| Public | POST | `/register` | PublicController | Public |

## /resend-verification

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/resend-verification` | PublicController | Public |
| Public | POST | `/resend-verification` | PublicController | Public |

## /reset-password

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/reset-password` | PublicController | Public |
| Public | POST | `/reset-password` | PublicController | Public |

## /reviews

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/reviews/{event}/{type}/{id}` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/reviews/{event}/{type}/{id}/changes` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/reviews/{event}/{type}/{id}/revise-planning` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/reviews/{event}/FINALIZATION/{id}/revise-final` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/reviews/{event}/PAPER/{id}/revise-paper` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/reviews/{event}/{type}/{id}/resubmit` | ReviewInboxController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/reviews` | ReviewInboxController | Signed-in account and operation permission |

## /shared-receipt

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/shared-receipt` | ReceiptShareController | Public form and scoped receipt code |
| Public | POST | `/shared-receipt` | ReceiptShareController | Public form and scoped receipt code |

## /sitemap.xml

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/sitemap.xml` | PublicController | Public |

## /staff-invitations

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | POST | `/staff-invitations/respond` | StaffInvitationController | Signed-in account and operation permission |

## /terms

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/terms` | PublicController | Public |

## /verify-email

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Public | GET | `/verify-email` | PublicController | Public |
| Public | POST | `/verify-email` | PublicController | Public |

## /workspaces

| User role | Method | Route | Controller | Access |
|---|---|---|---|---|
| Signed-in (see Access) | GET | `/workspaces/{space}/billing` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{space}/billing/preview` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{space}/billing/subscribe` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{space}/billing/trial` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{space}/billing/schedule` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{space}/billing/scheduled/{id}/withdraw` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{space}/billing/invoices/{id}` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{space}/billing/invoices/{id}/pdf` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{space}/billing/cancel` | BillingController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}/history` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/contacts` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/entries` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/contacts/link` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/reminders` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/import` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}/history/export` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/link` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/correct` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/entries/{key}/revise` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}/history/entries/{key}/versions` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/history/archive` | FamilyHistoryController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}/roles` | RoleDirectoryController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{workspace}/settings` | ScopedSettingsController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{workspace}/settings` | ScopedSettingsController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces` | WorkspaceController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/workspaces` | WorkspaceController | Signed-in account and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/profile` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/branding` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | GET | `/workspaces/{id}/logo` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/invite` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/invitations/{invite}/reissue` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/invitations/{invite}` | WorkspaceController | Signed-in account and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/revoke` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/member` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/transfer` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/transfer/decide` | WorkspaceController | Workspace membership and operation permission |
| Signed-in (see Access) | POST | `/workspaces/{id}/archive` | WorkspaceController | Workspace membership and operation permission |

