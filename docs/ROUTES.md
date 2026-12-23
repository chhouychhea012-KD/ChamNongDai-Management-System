# MVC route inventory

The application serves Spring MVC pages, forms and file downloads. Each POST uses Spring Security CSRF protection. The boundary column lists the first access requirement. Ownership, delegated grants, event state and independent review are enforced by the operation. See [permission boundaries](PERMISSION-MATRIX.md).

| Method | Route | Controller | Access boundary |
|---|---|---|---|
| GET | `/events/{event}/memories` | [MemoryController](../src/main/java/com/assignment/chamnongdai/controller/MemoryController.java) | Current event owner |
| POST | `/events/{event}/memories` | [MemoryController](../src/main/java/com/assignment/chamnongdai/controller/MemoryController.java) | Current event owner, CSRF, media and quota validation |
| GET | `/events/{event}/memories/{id}/media` | [MemoryController](../src/main/java/com/assignment/chamnongdai/controller/MemoryController.java) | Current event owner; event-scoped metadata lookup |
| POST | `/events/{event}/memories/{id}/caption` | [MemoryController](../src/main/java/com/assignment/chamnongdai/controller/MemoryController.java) | Current event owner, CSRF, current version |
| POST | `/events/{event}/memories/{id}/remove` | [MemoryController](../src/main/java/com/assignment/chamnongdai/controller/MemoryController.java) | Current event owner, CSRF, current version |
| POST | `/login` | SecurityConfig | Credentials |
| POST | `/logout` | SecurityConfig | Session logout |
| GET | `/admin` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/create` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/support` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/settings` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Super Administrator |
| POST | `/admin/settings/maintenance` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Super Administrator |
| POST | `/admin/settings/maintenance/{id}/cancel` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Super Administrator |
| POST | `/admin/settings` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Super Administrator |
| GET | `/admin/health` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/support/{id}` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/support/{id}` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/content` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/content` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/content/{id}/publish` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/plans` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/plans` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/plans/{id}/publish` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/directory` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/name` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/status` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/audit` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/bulk/preview` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/bulk/apply` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/users/export/{format}` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/audit/export/{format}` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/admin/users/{id:\d+}` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/profile` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/invitation/revoke` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/role` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| POST | `/admin/users/{id}/grants` | [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java) | Platform administrator |
| GET | `/events/{event}/analytics` | [AnalyticsController](../src/main/java/com/assignment/chamnongdai/controller/AnalyticsController.java) | Event membership and operation permission |
| GET | `/events/{event}/audit/entries/{id}` | [AuditEvidenceController](../src/main/java/com/assignment/chamnongdai/controller/AuditEvidenceController.java) | Event membership and operation permission |
| GET | `/admin/audit/entries/{id}` | [AuditEvidenceController](../src/main/java/com/assignment/chamnongdai/controller/AuditEvidenceController.java) | Platform administrator |
| GET | `/events/{event}/audit/anomalies` | [AuditEvidenceController](../src/main/java/com/assignment/chamnongdai/controller/AuditEvidenceController.java) | Event membership and operation permission |
| GET | `/admin/audit/anomalies` | [AuditEvidenceController](../src/main/java/com/assignment/chamnongdai/controller/AuditEvidenceController.java) | Platform administrator |
| GET | `/events/{event}/bank/qr` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/qr` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/qr/{id}/review` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/qr/{id}/publish` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/qr/withdraw` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| GET | `/events/{event}/bank/qr/{id}/image` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Event membership and operation permission |
| GET | `/invite/{token}/payment-qr` | [BankQrController](../src/main/java/com/assignment/chamnongdai/controller/BankQrController.java) | Invitation token |
| GET | `/workspaces/{space}/billing` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{space}/billing/preview` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{space}/billing/subscribe` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{space}/billing/trial` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{space}/billing/schedule` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{space}/billing/scheduled/{id}/withdraw` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{space}/billing/invoices/{id}` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{space}/billing/invoices/{id}/pdf` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{space}/billing/cancel` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Workspace membership and operation permission |
| GET | `/admin/billing` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Platform administrator |
| POST | `/admin/billing/{invoice}/verify` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Platform administrator |
| POST | `/admin/billing/refunds` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Platform administrator |
| POST | `/admin/billing/promotions` | [BillingController](../src/main/java/com/assignment/chamnongdai/controller/BillingController.java) | Platform administrator |
| GET | `/images/platform-logo` | [BrandingController](../src/main/java/com/assignment/chamnongdai/controller/BrandingController.java) | Public published logo |
| POST | `/admin/settings/logo` | [BrandingController](../src/main/java/com/assignment/chamnongdai/controller/BrandingController.java) | Super Administrator |
| POST | `/admin/settings/logo/reset` | [BrandingController](../src/main/java/com/assignment/chamnongdai/controller/BrandingController.java) | Super Administrator |
| GET | `/events/{event}/cash/history` | [CashHistoryController](../src/main/java/com/assignment/chamnongdai/controller/CashHistoryController.java) | Event membership and operation permission |
| GET | `/events/{event}/cash/history/workbook` | [CashHistoryController](../src/main/java/com/assignment/chamnongdai/controller/CashHistoryController.java) | Event membership and operation permission |
| GET | `/events/{event}/cash/history/handover/{id}` | [CashHistoryController](../src/main/java/com/assignment/chamnongdai/controller/CashHistoryController.java) | Event membership and operation permission |
| GET | `/calendar` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Signed-in account and operation permission |
| GET | `/admin/ceremony-types` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Platform administrator |
| POST | `/admin/ceremony-types/groups` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Platform administrator |
| POST | `/admin/ceremony-types/template` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Platform administrator |
| POST | `/admin/ceremony-types/fields` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Platform administrator |
| POST | `/events/{event}/setup/fields` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| POST | `/admin/ceremony-types` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Platform administrator |
| GET | `/events/{event}/setup` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| POST | `/events/{event}/setup/settings` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| POST | `/events/{event}/setup/profile` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| POST | `/events/{event}/setup/schedule` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| POST | `/events/{event}/setup/schedule/remove` | [CeremonyController](../src/main/java/com/assignment/chamnongdai/controller/CeremonyController.java) | Event membership and operation permission |
| GET | `/dashboard` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| GET | `/events/new` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/events` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/events/{id}/duplicate` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Event membership and operation permission |
| POST | `/profile` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/password` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| GET | `/profile` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| GET | `/account/security` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/email` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/close` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/avatar` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| GET | `/profile/avatar` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/avatar/remove` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/preferences` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/presentation` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| POST | `/profile/sessions/{key}/revoke` | [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java) | Signed-in account and operation permission |
| GET | `/events/{event}/approvals/policies` | [DecisionPolicyController](../src/main/java/com/assignment/chamnongdai/controller/DecisionPolicyController.java) | Event membership and operation permission |
| POST | `/events/{event}/approvals/policies` | [DecisionPolicyController](../src/main/java/com/assignment/chamnongdai/controller/DecisionPolicyController.java) | Event membership and operation permission |
| GET | `/events/{event}/audit` | [EventAuditController](../src/main/java/com/assignment/chamnongdai/controller/EventAuditController.java) | Event membership and operation permission |
| GET | `/events/{event}/audit/workbook` | [EventAuditController](../src/main/java/com/assignment/chamnongdai/controller/EventAuditController.java) | Event membership and operation permission |
| GET | `/events/{event}` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/readiness/tasks` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/readiness` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/edit` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/status` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/save` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/check-in` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/{guest}/archive` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/import` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/groups` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/stations/manage` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/stations/save` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/rates` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/rates` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/rates/{rate}/cancel` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/team` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/ownership` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/ownership/{transfer}` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/add` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/{user}/role` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/remove` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/stations` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/{id}/delete` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/groups/{id}/rename` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/groups/{id}/delete` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/stations/{id}/rename` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/stations/{id}/delete` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/gifts` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/gifts/{gift}` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/payments/verify` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/payments/{payment}/replace` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/request` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/revise` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/cash` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/open` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/close` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/count-notes` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/counts/{count}/receive` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/counts/{count}/retain` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/recovery` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/recovery/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/identity/request` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/identity/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/cancel` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/flag` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/resolve` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/amendments/request` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/amendments/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/handover` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/accounts` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/handover/cancel` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/handover/acknowledge` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/handover/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/cash/variance/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/approvals` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/gifts/{gift}/receipts/{version}` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/gifts/{gift}/receipts/{version}/download` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/adjustments/execute` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/reports/review` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/bank/reconciliation.xlsx` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/bank` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/accounts` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/accounts/{id}/verify` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/accounts/{id}/disable` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| POST | `/events/{event}/bank/statement` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/payments` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/online-payments` | [PaymentController](../src/main/java/com/assignment/chamnongdai/controller/PaymentController.java) | Event owner payment configuration |
| GET | `/events/{event}/ledger` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/csv` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/xlsx` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/pdf` | [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java) | Event membership and operation permission |
| GET | `/events/{event}/roles` | [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java) | Event membership and operation permission |
| POST | `/events/{event}/roles` | [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java) | Event membership and operation permission |
| POST | `/events/{event}/roles/copy` | [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java) | Event membership and operation permission |
| POST | `/events/{event}/roles/assign` | [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java) | Event membership and operation permission |
| POST | `/events/{event}/roles/deactivate` | [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/exports` | [ExportJobController](../src/main/java/com/assignment/chamnongdai/controller/ExportJobController.java) | Event membership and operation permission |
| POST | `/events/{event}/reports/exports` | [ExportJobController](../src/main/java/com/assignment/chamnongdai/controller/ExportJobController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/exports/{key}` | [ExportJobController](../src/main/java/com/assignment/chamnongdai/controller/ExportJobController.java) | Event membership and operation permission |
| GET | `/workspaces/{id}/history` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/contacts` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/entries` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/contacts/link` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/reminders` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/import` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{id}/history/export` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/link` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/correct` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/entries/{key}/revise` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{id}/history/entries/{key}/versions` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/history/archive` | [FamilyHistoryController](../src/main/java/com/assignment/chamnongdai/controller/FamilyHistoryController.java) | Workspace membership and operation permission |
| GET | `/events/{event}/record` | [GiftCaptureController](../src/main/java/com/assignment/chamnongdai/controller/GiftCaptureController.java) | Event membership and operation permission |
| POST | `/events/{event}/record/guest` | [GiftCaptureController](../src/main/java/com/assignment/chamnongdai/controller/GiftCaptureController.java) | Event membership and operation permission |
| POST | `/events/{event}/record` | [GiftCaptureController](../src/main/java/com/assignment/chamnongdai/controller/GiftCaptureController.java) | Event membership and operation permission |
| GET | `/events/{event}/attendance` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/attendance/export` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/attendance/walk-in` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/attendance/scan` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/{guest:[0-9]+}` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/{guest}/details` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/groups/preview` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/groups/preview` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/groups/commit` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/groups` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/relationships` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/relationships` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/groups/defaults` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/groups/{id}/settings` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/invitations` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/rsvp` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/draft` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/publish` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/payment-instructions` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/payment-instructions/withdraw` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/unpublish` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/{guest}/share` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/{guest}/telegram` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/{guest}/consent` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/{guest}/send` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/invitations/{guest}/revoke` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/rsvp/{guest}/update` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/seating` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/tables` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/seating/print` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/seating/export.xlsx` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/seating/export` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/tables` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/tables/{table}/remove` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/seating/assign` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/import` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/import/preview` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/events/{event}/guests/import/commit` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/import/template` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/import/{job}/errors` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/import/template.xlsx` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/export.xlsx` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| GET | `/events/{event}/guests/export` | [GuestOperationsController](../src/main/java/com/assignment/chamnongdai/controller/GuestOperationsController.java) | Event membership and operation permission |
| POST | `/invite/{token}/language` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| GET | `/invite/{token}` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| GET | `/invite/{token}/media/{image}` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| POST | `/invite/{token}/received` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| POST | `/invite/{token}/unsubscribe` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| POST | `/invite/{token}/rsvp` | [InvitationController](../src/main/java/com/assignment/chamnongdai/controller/InvitationController.java) | Invitation token |
| GET | `/give/{token}` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Active guest recording link token |
| POST | `/give/{token}` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Active guest recording link token, CSRF, rate limit, request key |
| POST | `/give/{token}/language` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Public |
| GET | `/events/{event}/qr` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Current event owner |
| POST | `/events/{event}/qr/issue` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Current event owner, CSRF |
| POST | `/events/{event}/qr/revoke` | [GuestIntakeController](../src/main/java/com/assignment/chamnongdai/controller/GuestIntakeController.java) | Current event owner, CSRF |
| GET | `/events/{event}/chamnongdai` | [ChamnongdaiController](../src/main/java/com/assignment/chamnongdai/controller/ChamnongdaiController.java) | Event owner, manager or finance role |
| POST | `/events/{event}/chamnongdai/declarations/{id}/reject` | [ChamnongdaiController](../src/main/java/com/assignment/chamnongdai/controller/ChamnongdaiController.java) | Event owner or manager, CSRF |
| GET | `/events/{event}/items` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| GET | `/events/{event}/items/custody` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| POST | `/events/{event}/items/custody` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| POST | `/events/{event}/items/custody/{id}` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| POST | `/events/{event}/items/categories` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| POST | `/events/{event}/items` | [ItemController](../src/main/java/com/assignment/chamnongdai/controller/ItemController.java) | Event membership and operation permission |
| GET | `/notifications/preferences` | [NoticeSettingsController](../src/main/java/com/assignment/chamnongdai/controller/NoticeSettingsController.java) | Signed-in account and operation permission |
| POST | `/notifications/preferences` | [NoticeSettingsController](../src/main/java/com/assignment/chamnongdai/controller/NoticeSettingsController.java) | Signed-in account and operation permission |
| GET | `/admin/notification-deliveries` | [NoticeSettingsController](../src/main/java/com/assignment/chamnongdai/controller/NoticeSettingsController.java) | Platform administrator |
| POST | `/admin/notification-deliveries/retry` | [NoticeSettingsController](../src/main/java/com/assignment/chamnongdai/controller/NoticeSettingsController.java) | Platform administrator |
| POST | `/notifications/channels` | [NotificationController](../src/main/java/com/assignment/chamnongdai/controller/NotificationController.java) | Signed-in account and operation permission |
| POST | `/notifications/channels/{id}/revoke` | [NotificationController](../src/main/java/com/assignment/chamnongdai/controller/NotificationController.java) | Signed-in account and operation permission |
| GET | `/notifications` | [NotificationController](../src/main/java/com/assignment/chamnongdai/controller/NotificationController.java) | Signed-in account and operation permission |
| POST | `/notifications/{id}` | [NotificationController](../src/main/java/com/assignment/chamnongdai/controller/NotificationController.java) | Signed-in account and operation permission |
| GET | `/events/{event}/reports/catalog` | [OperationsReportController](../src/main/java/com/assignment/chamnongdai/controller/OperationsReportController.java) | Event membership and operation permission |
| GET | `/events/{event}/reports/catalog/workbook` | [OperationsReportController](../src/main/java/com/assignment/chamnongdai/controller/OperationsReportController.java) | Event membership and operation permission |
| GET | `/events/{event}/paper-intake` | [PaperIntakeController](../src/main/java/com/assignment/chamnongdai/controller/PaperIntakeController.java) | Event membership and operation permission |
| POST | `/events/{event}/paper-intake` | [PaperIntakeController](../src/main/java/com/assignment/chamnongdai/controller/PaperIntakeController.java) | Event membership and operation permission |
| POST | `/events/{event}/paper-intake/{id}/review` | [PaperIntakeController](../src/main/java/com/assignment/chamnongdai/controller/PaperIntakeController.java) | Event membership and operation permission |
| POST | `/events/{event}/paper-intake/{id}/post` | [PaperIntakeController](../src/main/java/com/assignment/chamnongdai/controller/PaperIntakeController.java) | Event membership and operation permission |
| GET | `/account/phone` | [PhoneChangeController](../src/main/java/com/assignment/chamnongdai/controller/PhoneChangeController.java) | Signed-in account and operation permission |
| POST | `/account/phone/request` | [PhoneChangeController](../src/main/java/com/assignment/chamnongdai/controller/PhoneChangeController.java) | Signed-in account and operation permission |
| POST | `/account/phone/confirm` | [PhoneChangeController](../src/main/java/com/assignment/chamnongdai/controller/PhoneChangeController.java) | Signed-in account and operation permission |
| GET | `/events/{event}/planning` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| GET | `/events/{event}/tasks` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/milestones/{id}/schedule` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/milestones/{id}/complete` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/vendors` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/category` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/policy` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/vendors/reuse` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes/{quote}/expense` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes/{quote}/contract` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes/{quote}/deliverables` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/budgets` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/expenses` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| GET | `/events/{event}/planning/budget-workbook` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| GET | `/events/{event}/planning/expenses` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| GET | `/events/{event}/planning/export` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/expenses/state` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/returns` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/payments` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes/select` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/quotes/accept` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/milestones` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/comment` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/review` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/review-policy` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/planning/review-withdrawal` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/{task}/edit` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/{task}/archive` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/{task}/checklist` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/milestones/{id}` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| POST | `/events/{event}/tasks/status` | [PlanningController](../src/main/java/com/assignment/chamnongdai/controller/PlanningController.java) | Event membership and operation permission |
| GET | `/events/{event}/files/{kind}/{target}` | [PrivateImageController](../src/main/java/com/assignment/chamnongdai/controller/PrivateImageController.java) | Event membership and operation permission |
| POST | `/events/{event}/files/{kind}/{target}` | [PrivateImageController](../src/main/java/com/assignment/chamnongdai/controller/PrivateImageController.java) | Event membership and operation permission |
| POST | `/events/{event}/files/{kind}/{target}/remove` | [PrivateImageController](../src/main/java/com/assignment/chamnongdai/controller/PrivateImageController.java) | Event membership and operation permission |
| GET | `/events/{event}/files/image/{id}` | [PrivateImageController](../src/main/java/com/assignment/chamnongdai/controller/PrivateImageController.java) | Event membership and operation permission |
| GET | `/admin/settings/retention` | [ProfileRetentionController](../src/main/java/com/assignment/chamnongdai/controller/ProfileRetentionController.java) | Super Administrator |
| POST | `/admin/settings/retention/{id}` | [ProfileRetentionController](../src/main/java/com/assignment/chamnongdai/controller/ProfileRetentionController.java) | Super Administrator |
| GET | `/` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/about` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/privacy-policy` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/terms` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/help` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/features` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/faq` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/pricing` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/sitemap.xml` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/contact` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/contact` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/language` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/login` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/register` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/register` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/forgot-password` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/resend-verification` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/verify-email` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| GET | `/reset-password` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/forgot-password` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/resend-verification` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/verify-email` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/reset-password` | [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java) | Public |
| POST | `/events/{event}/gifts/{gift}/share` | [ReceiptShareController](../src/main/java/com/assignment/chamnongdai/controller/ReceiptShareController.java) | Event membership and operation permission |
| POST | `/events/{event}/gifts/{gift}/share/revoke` | [ReceiptShareController](../src/main/java/com/assignment/chamnongdai/controller/ReceiptShareController.java) | Event membership and operation permission |
| GET | `/shared-receipt` | [ReceiptShareController](../src/main/java/com/assignment/chamnongdai/controller/ReceiptShareController.java) | Public form and scoped receipt code |
| POST | `/shared-receipt` | [ReceiptShareController](../src/main/java/com/assignment/chamnongdai/controller/ReceiptShareController.java) | Public form and scoped receipt code |
| GET | `/reviews/{event}/{type}/{id}` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| POST | `/reviews/{event}/{type}/{id}/changes` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| POST | `/reviews/{event}/{type}/{id}/revise-planning` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| POST | `/reviews/{event}/FINALIZATION/{id}/revise-final` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| POST | `/reviews/{event}/PAPER/{id}/revise-paper` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| POST | `/reviews/{event}/{type}/{id}/resubmit` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| GET | `/reviews` | [ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java) | Signed-in account and operation permission |
| GET | `/admin/roles` | [RoleDirectoryController](../src/main/java/com/assignment/chamnongdai/controller/RoleDirectoryController.java) | Super Administrator |
| GET | `/admin/permissions` | [RoleDirectoryController](../src/main/java/com/assignment/chamnongdai/controller/RoleDirectoryController.java) | Super Administrator |
| GET | `/workspaces/{id}/roles` | [RoleDirectoryController](../src/main/java/com/assignment/chamnongdai/controller/RoleDirectoryController.java) | Workspace membership and operation permission |
| GET | `/events/{event}/team/roles` | [RoleDirectoryController](../src/main/java/com/assignment/chamnongdai/controller/RoleDirectoryController.java) | Event membership and operation permission |
| GET | `/admin/settings/preferences` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Super Administrator |
| GET | `/workspaces/{workspace}/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Workspace membership and operation permission |
| GET | `/events/{event}/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Event membership and operation permission |
| GET | `/profile/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Signed-in account and operation permission |
| POST | `/admin/settings/preferences` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Super Administrator |
| POST | `/workspaces/{workspace}/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Workspace membership and operation permission |
| POST | `/events/{event}/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Event membership and operation permission |
| POST | `/profile/settings` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Signed-in account and operation permission |
| GET | `/admin/master-data` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Platform administrator |
| POST | `/admin/master-data` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Platform administrator |
| POST | `/events/{event}/settings/presets` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Event membership and operation permission |
| POST | `/events/{event}/settings/financial` | [ScopedSettingsController](../src/main/java/com/assignment/chamnongdai/controller/ScopedSettingsController.java) | Event membership and operation permission |
| GET | `/account/mfa` | [SecondFactorController](../src/main/java/com/assignment/chamnongdai/controller/SecondFactorController.java) | Signed-in account and operation permission |
| POST | `/account/mfa/begin` | [SecondFactorController](../src/main/java/com/assignment/chamnongdai/controller/SecondFactorController.java) | Signed-in account and operation permission |
| POST | `/account/mfa/enroll` | [SecondFactorController](../src/main/java/com/assignment/chamnongdai/controller/SecondFactorController.java) | Signed-in account and operation permission |
| POST | `/account/mfa/challenge` | [SecondFactorController](../src/main/java/com/assignment/chamnongdai/controller/SecondFactorController.java) | Signed-in account and operation permission |
| GET | `/events/{event}/cash/shifts/{shift}/receipts` | [ShiftReceiptController](../src/main/java/com/assignment/chamnongdai/controller/ShiftReceiptController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/invite` | [StaffInvitationController](../src/main/java/com/assignment/chamnongdai/controller/StaffInvitationController.java) | Event membership and operation permission |
| POST | `/events/{event}/team/invitations/revoke` | [StaffInvitationController](../src/main/java/com/assignment/chamnongdai/controller/StaffInvitationController.java) | Event membership and operation permission |
| POST | `/staff-invitations/respond` | [StaffInvitationController](../src/main/java/com/assignment/chamnongdai/controller/StaffInvitationController.java) | Signed-in account and operation permission |
| GET | `/workspaces` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Signed-in account and operation permission |
| POST | `/workspaces` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Signed-in account and operation permission |
| GET | `/workspaces/{id}` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/profile` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/branding` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| GET | `/workspaces/{id}/logo` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/invite` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/invitations/{invite}/reissue` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/invitations/{invite}` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Signed-in account and operation permission |
| POST | `/workspaces/{id}/revoke` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/member` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/transfer` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/transfer/decide` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/workspaces/{id}/archive` | [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java) | Workspace membership and operation permission |
| POST | `/events/{event}/chamnongdai/quick` | [ChamnongdaiController](../src/main/java/com/assignment/chamnongdai/controller/ChamnongdaiController.java) | Event membership and operation permission |
| POST | `/events/{event}/online-payments/{provider}` | [PaymentController](../src/main/java/com/assignment/chamnongdai/controller/PaymentController.java) | Event owner payment configuration |
| POST | `/payments/callback/{provider}` | [PaymentController](../src/main/java/com/assignment/chamnongdai/controller/PaymentController.java) | Provider callback; rate limited and CSRF exempt |
| POST | `/navigation/context` | [CustomerNavigationController](../src/main/java/com/assignment/chamnongdai/controller/CustomerNavigationController.java) | Signed-in account and operation permission |
| POST | `/give/{token}/pay` | [GuestPaymentController](../src/main/java/com/assignment/chamnongdai/controller/GuestPaymentController.java) | Public guest payment initiation |
| GET | `/give/{token}/pay/{payment}` | [GuestPaymentController](../src/main/java/com/assignment/chamnongdai/controller/GuestPaymentController.java) | Public guest payment status |
