# ChamNongDai UI/UX audit

Scope: all 97 page templates under `src/main/resources/templates` (fragments excluded). Nothing was run in a browser.

## How ratings were produced

- **Reviewed** pages were read in full (Reviewed = yes). Their status is a judgement.
- **Not reviewed in detail** pages were measured only: size, tables, forms, paragraphs, and whether any design-system class is present (`ui-pilot`, `metric`, `action-card`, `feature-grid`, `empty-state`, `section-heading`, ...). "NEEDS REDESIGN (indicator)" means no design-system class was found. It does not mean the page is broken or lacks function.
- "Controller (name scan)" is the controller that names the template string. Many pages are rendered through shared page-population code, so an empty value means "not found by scan", not "missing".
- No page is classified BROKEN or MISSING here: no route in `docs/ROUTES.md` was found without a template, but this was not tested by requesting the routes.

## Summary

- COMPLETE: 1
- COMPLETE (support page): 11
- NEEDS REDESIGN: 1
- NEEDS REDESIGN (indicator): 66
- PARTIAL: 2
- PARTIAL (indicator): 8
- REDESIGNED: 8

## Pages

| Template | User role | Controller (name scan) | Reviewed | Status | Notes |
|---|---|---|---|---|---|
| admin/account | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 4 form(s), 0 table(s), 2 paragraph(s). |
| admin/audit | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| admin/billing | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 0 table(s), 6 paragraph(s). |
| admin/bulk | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 1 paragraph(s). |
| admin/ceremony-types | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 5 form(s), 0 table(s), 1 paragraph(s). |
| admin/content | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 2 paragraph(s). |
| admin/directory | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| admin/health | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 0 form(s), 0 table(s), 1 paragraph(s). |
| admin/index | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | yes | PARTIAL | Has stats, chart and directory (ui-pilot). Dense; not simplified. |
| admin/notice-deliveries | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | NoticeSettingsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 2 paragraph(s). |
| admin/plans | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 0 table(s), 3 paragraph(s). |
| admin/retention | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 5 paragraph(s). |
| admin/role-catalog | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 0 paragraph(s). |
| admin/settings | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 7 form(s), 0 table(s), 6 paragraph(s). |
| admin/support | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). Table without responsive wrapper. |
| admin/ticket | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | AdminController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 3 paragraph(s). |
| audit/anomalies | Signed-in | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| audit/detail | Signed-in | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| auth/login | Public | PublicController | yes | REDESIGNED | Done earlier (Codex). |
| auth/mfa | Public | not found by scan | no | PARTIAL (indicator) | Some design-system classes; 3 form(s), 0 table(s), 5 paragraph(s). |
| auth/recovery | Public | PublicController | yes | COMPLETE | Uses auth layout; plain but consistent. Could add password toggles. |
| auth/register | Public | PublicController | yes | REDESIGNED | Labelled fields, password toggles, hint, terms checkbox. |
| dashboard/calendar | Signed-in | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 2 paragraph(s). |
| dashboard/index | Signed-in | DashboardController | yes | PARTIAL | Event cards with shortcuts (Memories shortcut added). Still dense: metrics, guide, activity, staff-invite form on one page. |
| dashboard/new-event | Signed-in | DashboardController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 1 paragraph(s). |
| dashboard/notice-settings | Signed-in | NoticeSettingsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 3 paragraph(s). |
| dashboard/notifications | Signed-in | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 0 table(s), 3 paragraph(s). |
| dashboard/phone | Signed-in | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 4 paragraph(s). |
| dashboard/profile | Signed-in | DashboardController | no | NEEDS REDESIGN (indicator) | No design-system classes; 8 form(s), 0 table(s), 6 paragraph(s). |
| dashboard/review-detail | Signed-in | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 5 form(s), 0 table(s), 7 paragraph(s). |
| dashboard/reviews | Signed-in | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 1 paragraph(s). |
| error/400 | Public | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| error/403 | Public | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| error/404 | Public | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| error/500 | Public | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| event/analytics | Event members (role gates inside page) | not found by scan | no | PARTIAL (indicator) | Some design-system classes; 1 form(s), 2 table(s), 2 paragraph(s). |
| event/approvals | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 7 form(s), 4 table(s), 14 paragraph(s). |
| event/attendance | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 1 table(s), 0 paragraph(s). |
| event/audit | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| event/bank | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 4 form(s), 1 table(s), 5 paragraph(s). |
| event/bank-qr | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 4 form(s), 0 table(s), 3 paragraph(s). |
| event/cash | Event members (role gates inside page) | EventController | no | PARTIAL (indicator) | Some design-system classes; 8 form(s), 3 table(s), 4 paragraph(s). |
| event/cash-history | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 2 table(s), 0 paragraph(s). |
| event/decision-policies | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 1 paragraph(s). |
| event/digital-entry | Event members (role gates inside page) | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| event/expense-search | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 0 form(s), 2 table(s), 0 paragraph(s). |
| event/export-jobs | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| event/files | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 1 paragraph(s). |
| event/gift-detail | Event members (role gates inside page) | EventController | no | PARTIAL (indicator) | Some design-system classes; 9 form(s), 3 table(s), 12 paragraph(s). |
| event/gifts | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 5 paragraph(s). |
| event/group-preview | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 1 paragraph(s). |
| event/groups | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 2 table(s), 1 paragraph(s). Table without responsive wrapper. |
| event/guest-detail | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 5 paragraph(s). |
| event/guest-import | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 1 table(s), 4 paragraph(s). |
| event/guests | Event members (role gates inside page) | EventController | no | PARTIAL (indicator) | Some design-system classes; 10 form(s), 1 table(s), 3 paragraph(s). |
| event/handover-receipt | Event members (role gates inside page) | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| event/invitations | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 11 form(s), 1 table(s), 14 paragraph(s). |
| event/item-custody | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 5 form(s), 0 table(s), 6 paragraph(s). |
| event/item-transfer-form | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 3 paragraph(s). |
| event/items | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 4 form(s), 1 table(s), 6 paragraph(s). |
| event/journal | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 0 paragraph(s). |
| event/memories | Event owner only | MemoryController | yes | REDESIGNED | Gallery grid with photo thumbnails and video first-frame previews, lightbox viewer, Photos/Videos filter, tap-to-choose upload with type/size checks, photo preview, upload progress bar (XHR), friendly empty state. Owner check, storage limits and validation unchanged (backend not modified). Not run in a browser. |
| event/overview | Event members (role gates inside page) | EventController | yes | REDESIGNED | Hero strip, countdown, lifecycle steps, attendance progress, role-aware shortcut cards. Forms below unchanged. |
| event/paper-intake | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 0 table(s), 4 paragraph(s). |
| event/planning | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 19 form(s), 1 table(s), 20 paragraph(s). |
| event/planning-reviews | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 4 paragraph(s). |
| event/rates | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 1 table(s), 1 paragraph(s). |
| event/receipt | Event members (role gates inside page) | EventController | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| event/record | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 3 form(s), 1 table(s), 4 paragraph(s). |
| event/report-catalog | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| event/reports | Event members (role gates inside page) | EventController | no | PARTIAL (indicator) | Some design-system classes; 3 form(s), 2 table(s), 12 paragraph(s). |
| event/roles | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 6 form(s), 1 table(s), 5 paragraph(s). |
| event/seating | Event members (role gates inside page) | GuestOperationsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 5 form(s), 1 table(s), 3 paragraph(s). |
| event/seating-print | Event members (role gates inside page) | GuestOperationsController | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| event/setup | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 6 form(s), 0 table(s), 7 paragraph(s). |
| event/shift-receipts | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 0 form(s), 1 table(s), 1 paragraph(s). |
| event/station-form | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 0 paragraph(s). |
| event/stations | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 1 paragraph(s). |
| event/tasks | Event members (role gates inside page) | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 9 form(s), 0 table(s), 8 paragraph(s). |
| event/team | Event members (role gates inside page) | EventController | no | NEEDS REDESIGN (indicator) | No design-system classes; 10 form(s), 1 table(s), 6 paragraph(s). |
| public/about | Public | PublicController | yes | NEEDS REDESIGN | Text-only panel; no visuals. |
| public/contact | Public | PublicController | yes | REDESIGNED | Heading, intro, wider form; backend unchanged. |
| public/home | Public | PublicController | yes | REDESIGNED | Rebuilt in Phase 3 (hero, features, steps, memories sample, FAQ, CTA). |
| public/invitation | Public | not found by scan | no | PARTIAL (indicator) | Some design-system classes; 4 form(s), 0 table(s), 13 paragraph(s). |
| public/page | Public | PublicController | yes | REDESIGNED | Features grid; FAQ and Help rebuilt with collapsible answers and search. Terms/Privacy show published content or an empty state. |
| public/pricing | Public | PublicController | yes | REDESIGNED | Plan cards from real plan_version rows; localized plan names. |
| public/shared-receipt | Public | not found by scan | no | COMPLETE (support page) | Receipt, print or error page; not a designed screen. |
| settings/master | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | ScopedSettingsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |
| settings/preferences | ADMIN / SUPER_ADMIN (SUPER_ADMIN for roles, settings, plans, billing, ceremony types, retention, preferences) | ScopedSettingsController | no | NEEDS REDESIGN (indicator) | No design-system classes; 5 form(s), 0 table(s), 9 paragraph(s). |
| workspace/billing | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 9 paragraph(s). |
| workspace/detail | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 8 form(s), 0 table(s), 10 paragraph(s). |
| workspace/history | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 11 form(s), 2 table(s), 11 paragraph(s). |
| workspace/history-versions | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 0 form(s), 0 table(s), 3 paragraph(s). |
| workspace/index | Workspace members | not found by scan | no | PARTIAL (indicator) | Some design-system classes; 2 form(s), 0 table(s), 0 paragraph(s). |
| workspace/invoice | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 0 table(s), 2 paragraph(s). |
| workspace/quote | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 2 form(s), 0 table(s), 9 paragraph(s). |
| workspace/roles | Workspace members | not found by scan | no | NEEDS REDESIGN (indicator) | No design-system classes; 1 form(s), 1 table(s), 1 paragraph(s). |

## Priorities (customer first)

1. Event memories page: gallery grid, mobile-first upload, preview, upload progress.
2. Guest list, attendance and invitations pages: large, form-heavy, no summary cards or visual status.
3. Client dashboard: reduce density; separate profile, security and notification settings pages.
4. Event tasks and planning: very long single pages; need tabs or accordions.
5. Admin pages without design-system classes: account, billing, bulk, ceremony-types, content, health, plans, support, ticket, retention.
6. About page and recovery pages: small visual upgrade.

## Known gaps in this audit

- The database-to-UI mapping (`docs/CHAMNONGDAI-DATABASE-TO-UI-MAPPING.md`) and missing-pages document were not produced yet. They require reading every migration and service.
- Role statements per page come from folder and `docs/ROUTES.md`, not from running the app as each role.

## Change log

- Memories gallery and mobile upload: rebuilt (template, CSS, JS, 13 message keys). Existing `MemoryHttpTest` assertions (`multipart/form-data`, preserved caption value) still match the markup.
