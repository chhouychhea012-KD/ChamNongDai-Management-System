# Database-to-UI compatibility mapping

## Scope and evidence

Reviewed 99 existing migration files, in numeric order, including subsequent ALTER TABLE statements, functions, triggers and views. They declare 142 tables before the memories extension. The route inventory contains 373 HTTP method/path entries. PostgreSQL catalog verification and full column/constraint details will be recorded separately after running Flyway on an isolated test database.

Existing production migrations are not rewritten. Application data is accessed through Store/JdbcTemplate and domain services. The server-rendered frontend uses Spring MVC page models and form binding, not a generic REST API.

## Feature mapping before implementation

| UI feature / pages | Existing tables | Relevant source fields | Existing HTTP integration |
|---|---|---|---|
| Account/profile | app_user, account_session, account_token, account_phone_change | id, email, display_name, password_hash, role, enabled; inspect profile, preference and verification ALTERs | GET /profile; POST /profile; POST /profile/password; POST /profile/email; account security routes |
| User event dashboard | wedding, event_member, workspace, workspace_member | wedding.id, owner_id, workspace_id, name, status, event_date; event_member.event_id, user_id, role | GET /dashboard; DashboardService.overview applies ownership/membership and financial read grants |
| Event setup/overview | wedding, ceremony_type, event_rate_history, readiness_attestation | owner_id, name, bride, groom, venue, event_date, fx; history and readiness fields | GET /events/{id}; POST /events; POST /events/{id}/edit; POST /events/{id}/status |
| Event team/read grants | event_member, event_read_role, event_read_grant, event_read_assignment, staff_invitation, staff_schedule | event_id, user_id, role; role_id, permission | GET /events/{id}/team; EventRoleController; StaffInvitationController |
| Guest directory/groups | guest, guest_group, guest_relationship, attendance_history | guest.event_id, id, name, phone, side, group_id, invited, attended, checked_in_at | GET /events/{id}/guests; EventController and GuestOperationsController forms |
| Invitation/RSVP/seating | personal_invitation, invitation_draft, invitation_revision, invitation_revision_image, rsvp_history, seating_table, seat_assignment | event_id; guest_id / image_id; invitation token digests and versions as defined in SQL | GuestOperationsController, InvitationController; scoped /invite/{token} pages |
| Gift recording/book/details | gift, payment, gift_item, gift_receipt, ledger_entry | gift.event_id, guest_id, giver_name, created_by, request_key; payment.gift_id, method, currency, amount, status; ledger_entry.amount, fx | GET/POST /events/{id}/record; GET /events/{id}/gifts; gift details and receipt routes |
| Digital payment review | payment, receiving_account, bank_statement_line, payment_replacement, legacy_payment_match | event_id, method, currency, amount, reference, verified_by; account/statement snapshots in later migrations | EventController bank and approvals forms; BankQrController review/publication routes |
| Cashier/custody | cashier_shift, shift_count, cash_movement, handover, custody_account, custody_movement, shift_custody_receipt | event_id, user_id, station_id, status, opening_usd, opening_khr; original currency amounts and count versions | GET /events/{id}/cash; EventController and CashHistoryController forms/downloads |
| Corrections/refunds | adjustment, refund_inquiry, ledger_entry, review_change_request | event_id, payment_id, delta, kind, status, requested_by, reviewed_by; immutable review versions | Gift-detail forms; ReviewInboxController; domain services enforce independent review |
| Budgets/expenses/vendors/tasks | budget_allocation, plan_expense, expense_payment, expense_return, plan_vendor, plan_task, vendor_quote, task_milestone | event_id; category/currency/amount, assignee and date/status fields verified in catalog inventory | PlanningController; CeremonyController; review policies and decisions |
| Family history | family_contact, historical_gift, family_guest_link, history_revision, contact_alias, family_import | workspace_id / event_id links as declared in source; actor and source/direction history | FamilyHistoryController; authorized workspace history routes |
| Reports/exports/audit | ledger_entry, cash_movement, payment, gift, adjustment, event_final_report, audit_log, report_export_job | event_id, currency, signed amount, fx, actor_id, action, detail; report views and export states | OperationsReportController; AnalyticsController; EventAuditController; ExportJobController |
| Public content/help/contact/plans | site_content, support_ticket, plan_version | published content fields and language; contact name/email/subject/message validated by controller/service | GET /; /about; /features; /help; /faq; /pricing; GET/POST /contact |
| Workspace/billing | workspace, workspace_member, workspace_transfer, workspace_subscription, billing_invoice, billing_payment, billing_refund | workspace ownership; invoice/payment identifiers, versions, original amounts and statuses | WorkspaceController; BillingController; explicit quote consent and independent confirmation |
| Platform administration | app_user, site_content, support_ticket, platform_setting_history, maintenance_window, admin_grant_change | role, enabled; setting and content versions; actor and permission snapshots | AdminController and scoped administrative controllers; no automatic event finance access |
| Notifications | user_notice, notice_preference, notice_delivery, notice_subscription, external_notice_delivery | recipient, channel, consent_at, revoked_at, status, attempts, next_attempt | NotificationController; NoticeSettingsController; operator relays where configured |
| Existing evidence images | private_image | id, event_id, kind, target_id, caption, uploaded_by, media_type, width, height, content, sha256, created_at, removed_at | GET/POST /events/{event}/files/{kind}/{target}; GET /events/{event}/files/image/{id}; POST removal |
| Private photo/video memories (gap) | No suitable general-purpose table or endpoint exists in V1-V128 | Existing images are 3 MB JPEG/PNG evidence and consented invitation selections; no video metadata/storage lifecycle | Proposed V129 event_memory and /events/{event}/memories MVC endpoints; files outside static resources; current event owner only |

## Existing tables (before V129)

`account_phone_change`, `account_session`, `account_token`, `adjustment`, `admin_grant_change`, `app_user`, `attendance_history`, `attendance_request`, `audit_log`, `bank_qr_asset`, `bank_qr_decision`, `bank_qr_publication`, `bank_statement_line`, `billing_invoice`, `billing_payment`, `billing_promotion`, `billing_refund`, `budget_allocation`, `cash_movement`, `cashier_shift`, `ceremony_field`, `ceremony_field_value`, `ceremony_group_default`, `ceremony_type`, `contact_alias`, `contact_alias_history`, `contract_deliverable`, `currency_definition`, `custody_account`, `custody_movement`, `display_setting_change`, `event_audit_access`, `event_decision_policy`, `event_decision_return`, `event_decision_target`, `event_decision_vote`, `event_final_report`, `event_financial_preset`, `event_item_category`, `event_member`, `event_owner_transfer`, `event_policy_revision`, `event_rate_history`, `event_read_assignment`, `event_read_grant`, `event_read_permission`, `event_read_role`, `event_required_field`, `expense_payment`, `expense_return`, `external_notice_delivery`, `family_contact`, `family_guest_link`, `family_import`, `family_reminder`, `gift`, `gift_identity_request`, `gift_item`, `gift_receipt`, `guest`, `guest_group`, `guest_import`, `guest_import_row`, `guest_relationship`, `handover`, `historical_gift`, `history_revision`, `invitation_delivery`, `invitation_destination`, `invitation_draft`, `invitation_draft_image`, `invitation_page`, `invitation_revision`, `invitation_revision_image`, `item_history`, `item_transfer`, `item_transfer_decision`, `ledger_entry`, `legacy_payment_match`, `maintenance_window`, `master_preset`, `master_preset_revision`, `mfa_recovery`, `notice_delivery`, `notice_outbox`, `notice_preference`, `notice_subscription`, `paper_intake`, `payment`, `payment_replacement`, `personal_invitation`, `plan_expense`, `plan_task`, `plan_vendor`, `plan_version`, `planning_category`, `planning_review_decision`, `planning_review_policy`, `planning_review_request`, `planning_review_withdrawal`, `platform_logo`, `platform_setting_history`, `policy_acceptance`, `private_image`, `private_image_purge`, `profile_redaction`, `promotion_redemption`, `rate_cancellation`, `readiness_attestation`, `receipt_share`, `receiving_account`, `refund_inquiry`, `report_export_job`, `review_change_request`, `review_change_submission`, `rsvp_history`, `seat_assignment`, `seating_table`, `shift_count`, `shift_custody_receipt`, `shift_custody_withdrawal`, `shift_recovery`, `site_content`, `staff_invitation`, `staff_schedule`, `station`, `support_note`, `support_ticket`, `task_assignment_history`, `task_check`, `task_comment`, `task_milestone`, `user_notice`, `vendor_quote`, `wedding`, `workspace`, `workspace_audit`, `workspace_brand_profile`, `workspace_invite`, `workspace_member`, `workspace_subscription`, `workspace_transfer`

## Every existing page/form integration

The table below records every template, its literal form field names, and its exact existing Thymeleaf action expressions. Form names are request parameters, not claims that an identically named SQL column exists. Controller/service mapping and the PostgreSQL catalog provide the explicit translation (for example `date` to `wedding.event_date`, `name` to `app_user.display_name`, and gift `cashUsd`/`cashKhr` to separate `payment` rows). No field or endpoint is invented by this inventory.

| Template | Form method and action | Submitted fields |
|---|---|---|
| `admin/account.html` | `POST @{/admin/users/{id}/profile(id=${person.id})}` | `address`, `khmer`, `name`, `phone` |
| `admin/account.html` | `POST @{/admin/users/{id}/invitation/revoke(id=${person.id})}` |  |
| `admin/account.html` | `POST @{/admin/users/{id}/role(id=${person.id})}` | `reason`, `role` |
| `admin/account.html` | `POST @{/admin/users/{id}/grants(id=${person.id})}` | `granted`, `key`, `reason` |
| `admin/audit.html` | `GET current page` | `action`, `actor`, `from`, `module`, `q`, `target`, `until` |
| `admin/billing.html` | `POST @{/admin/billing/refunds}` | `amount`, `confirmed`, `currency`, `invoice`, `reference` |
| `admin/billing.html` | `POST @{/admin/billing/{id}/verify(id=${i.id})}` | `amount`, `confirmed`, `currency`, `reference` |
| `admin/billing.html` | `POST @{/admin/billing/promotions}` | `code`, `discount`, `expires`, `limit`, `plan` |
| `admin/bulk.html` | `POST @{/admin/users/bulk/apply}` | `enabled`, `ids`, `reason` |
| `admin/ceremony-types.html` | `POST @{/admin/ceremony-types}` | `active`, `code`, `nameEn`, `nameKm` |
| `admin/ceremony-types.html` | `POST @{/admin/ceremony-types}` | `active`, `code`, `nameEn`, `nameKm` |
| `admin/ceremony-types.html` | `POST @{/admin/ceremony-types/fields}` | `ceremony`, `choices`, `code`, `kind`, `label`, `position`, `required` |
| `admin/ceremony-types.html` | `POST @{/admin/ceremony-types/groups}` | `active`, `ceremony`, `en`, `km`, `position`, `side` |
| `admin/ceremony-types.html` | `POST @{/admin/ceremony-types/template}` | `ceremony`, `en`, `invitations`, `km`, `seating` |
| `admin/content.html` | `POST @{/admin/content}` | `body`, `locale`, `page`, `title` |
| `admin/content.html` | `POST @{/admin/content/{id}/publish(id=${d.id})}` |  |
| `admin/directory.html` | `GET current page` | `q` |
| `admin/health.html` | Read-only view / linked actions; see template and route inventory | No form |
| `admin/index.html` | `GET current page` | `q`, `role`, `sort`, `status` |
| `admin/index.html` | `POST @{/admin/users/{id}/name(id=${u.id})}` | `name` |
| `admin/index.html` | `POST @{/admin/users/{id}/status(id=${u.id})}` | `enabled`, `reason` |
| `admin/index.html` | `POST @{/admin/users/bulk/preview}` | `enabled`, `reason` |
| `admin/index.html` | `POST @{/admin/users/create}` | `email`, `name`, `role` |
| `admin/notice-deliveries.html` | `POST @{/admin/notification-deliveries/retry}` | `id` |
| `admin/plans.html` | `POST @{/admin/plans}` | `code`, `configureFeatures`, `currency`, `details`, `events`, `exports`, `features`, `guests`, `invoiceDays`, `period`, `price`, `staff`, `trialDays`, `version` |
| `admin/plans.html` | `POST @{/admin/plans/{id}/publish(id=${p.id})}` | `retire` |
| `admin/plans.html` | `POST @{/admin/plans/{id}/publish(id=${p.id})}` | `retire` |
| `admin/retention.html` | `POST @{/admin/settings/retention/{id}(id=${candidate.id})}` | `confirmed` |
| `admin/role-catalog.html` | `GET current page` | `scope` |
| `admin/settings.html` | `POST @{/admin/settings}` | `key`, `value` |
| `admin/settings.html` | `POST @{/admin/settings}` | `key`, `value` |
| `admin/settings.html` | `POST @{/admin/settings/logo}` | `file` |
| `admin/settings.html` | `POST @{/admin/settings/logo/reset}` | `confirmed` |
| `admin/settings.html` | `POST @{/admin/settings}` | `confirmed`, `key`, `reset` |
| `admin/settings.html` | `POST @{/admin/settings/maintenance}` | `confirmed`, `en`, `end`, `km`, `pause`, `start` |
| `admin/settings.html` | `POST @{/admin/settings/maintenance/{id}/cancel(id=${w.id})}` | `confirmed` |
| `admin/support.html` | `GET current page` | `status` |
| `admin/ticket.html` | `POST @{/admin/support/{id}(id=${ticket.id})}` | `assigned`, `note`, `status` |
| `audit/anomalies.html` | Read-only view / linked actions; see template and route inventory | No form |
| `audit/detail.html` | Read-only view / linked actions; see template and route inventory | No form |
| `auth/login.html` | `POST @{/login}` | `password`, `username` |
| `auth/mfa.html` | `POST @{/account/mfa/begin}` | `password` |
| `auth/mfa.html` | `POST @{/account/mfa/enroll}` | `code` |
| `auth/mfa.html` | `POST @{/account/mfa/challenge}` | `code` |
| `auth/recovery.html` | `POST @{__${route}__}` | `email` |
| `auth/recovery.html` | `POST @{__${route}__}` | `confirm`, `password`, `token` |
| `auth/register.html` | `POST @{/register}` | `confirm`, `email`, `name`, `password`, `phone`, `terms` |
| `dashboard/calendar.html` | `GET current page` | `date`, `period` |
| `dashboard/index.html` | `GET @{/dashboard}` | `end`, `q`, `start`, `status`, `type`, `view`, `workspace` |
| `dashboard/index.html` | `POST @{/staff-invitations/respond}` | `accept`, `code` |
| `dashboard/new-event.html` | `POST @{/events}` | `address`, `baseCurrency`, `bride`, `ceremony`, `contact`, `cover`, `date`, `end`, `eventLocale`, `expected`, `fx`, `groom`, `groupDefaults`, `host`, `name`, `start`, `venue`, `workspace` |
| `dashboard/notice-settings.html` | `POST @{/notifications/preferences}` | `email`, `end`, `start` |
| `dashboard/notifications.html` | `POST @{/notifications/{id}(id=${n.id})}` | `action` |
| `dashboard/notifications.html` | `POST @{/notifications/channels}` | `channel`, `consent`, `grant` |
| `dashboard/notifications.html` | `POST @{/notifications/channels/{id}/revoke(id=${s.id})}` |  |
| `dashboard/phone.html` | `POST @{/account/phone/request}` | `number`, `password` |
| `dashboard/phone.html` | `POST @{/account/phone/confirm}` | `code`, `intent` |
| `dashboard/profile.html` | `POST @{/profile}` | `name` |
| `dashboard/profile.html` | `POST @{/profile/password}` | `confirm`, `currentPassword`, `newPassword` |
| `dashboard/profile.html` | `POST @{/profile/preferences}` | `address`, `locale`, `nameKm`, `timezone` |
| `dashboard/profile.html` | `POST @{/profile/sessions/{key}/revoke(key=${s.session_key})}` |  |
| `dashboard/profile.html` | `POST @{/profile/avatar}` | `image` |
| `dashboard/profile.html` | `POST @{/profile/avatar/remove}` |  |
| `dashboard/profile.html` | `POST @{/profile/email}` | `email`, `password` |
| `dashboard/profile.html` | `POST @{/profile/close}` | `confirm`, `password` |
| `dashboard/review-detail.html` | `POST @{/reviews/{e}/{t}/{id}/changes(e=${eid},t=${request.type},id=${request.id})}` | `reason` |
| `dashboard/review-detail.html` | `POST @{/reviews/{e}/{t}/{id}/revise-planning(e=${eid},t=${request.type},id=${request.id})}` | `amount`, `explanation` |
| `dashboard/review-detail.html` | `POST @{/reviews/{e}/FINALIZATION/{id}/revise-final(e=${eid},id=${request.id})}` | `explanation` |
| `dashboard/review-detail.html` | `POST @{/reviews/{e}/PAPER/{id}/revise-paper(e=${eid},id=${request.id})}` | `explanation`, `fx`, `item`, `khr`, `usd` |
| `dashboard/review-detail.html` | `POST @{/reviews/{e}/{t}/{id}/resubmit(e=${eid},t=${request.type},id=${request.id})}` | `explanation`, `revised` |
| `dashboard/reviews.html` | `GET @{/reviews}` | `end`, `event`, `mode`, `start`, `type` |
| `error/400.html` | Read-only view / linked actions; see template and route inventory | No form |
| `error/403.html` | Read-only view / linked actions; see template and route inventory | No form |
| `error/404.html` | Read-only view / linked actions; see template and route inventory | No form |
| `error/500.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/analytics.html` | `GET current page` | `dimension` |
| `event/approvals.html` | `POST @{/events/{id}/payments/verify(id=${event.id})}` | `approve`, `legacyAccount`, `payment`, `reason` |
| `event/approvals.html` | `POST @{/events/{id}/adjustments/review(id=${event.id})}` | `approve`, `id`, `reason` |
| `event/approvals.html` | `POST @{/events/{id}/cash/handover/review(id=${event.id})}` | `approve`, `id` |
| `event/approvals.html` | `POST @{/events/{id}/cash/variance/review(id=${event.id})}` | `approve`, `count`, `id`, `reason` |
| `event/approvals.html` | `POST @{/events/{e}/cash/recovery/review(e=${event.id})}` | `approve`, `id`, `reason` |
| `event/approvals.html` | `POST @{/events/{e}/adjustments/resolve(e=${event.id})}` | `inquiry`, `outcome`, `reason` |
| `event/approvals.html` | `POST @{/events/{e}/identity/review(e=${event.id})}` | `approve`, `id`, `reason` |
| `event/attendance.html` | `POST @{/events/{e}/attendance/walk-in(e=${event.id})}` | `duplicate`, `name`, `people`, `reason`, `returnTo`, `side` |
| `event/attendance.html` | `GET current page` | `date`, `group`, `side`, `staff` |
| `event/audit.html` | `GET current page` | `action`, `actor`, `from`, `module`, `target`, `until` |
| `event/bank-qr.html` | `POST @{/events/{e}/bank/qr(e=${eid})}` | `account`, `file` |
| `event/bank-qr.html` | `POST @{/events/{e}/bank/qr/{id}/review(e=${eid},id=${r.id})}` | `approve`, `identifier`, `reason` |
| `event/bank-qr.html` | `POST @{/events/{e}/bank/qr/{id}/publish(e=${eid},id=${r.id})}` | `consent` |
| `event/bank-qr.html` | `POST @{/events/{e}/bank/qr/withdraw(e=${eid})}` |  |
| `event/bank.html` | `POST @{/events/{e}/bank/accounts/{id}/verify(e=${event.id},id=${a.id})}` |  |
| `event/bank.html` | `POST @{/events/{e}/bank/accounts/{id}/disable(e=${event.id},id=${a.id})}` |  |
| `event/bank.html` | `POST @{/events/{id}/bank/accounts(id=${event.id})}` | `bankName`, `currency`, `identifier` |
| `event/bank.html` | `POST @{/events/{id}/bank/statement(id=${event.id})}` | `account`, `amount`, `date`, `reference` |
| `event/cash-history.html` | `GET current page` | `cashier`, `from`, `station`, `status`, `through` |
| `event/cash.html` | `POST @{/events/{id}/cash/open(id=${event.id})}` | `khr`, `station`, `usd` |
| `event/cash.html` | `POST @{/events/{id}/cash/close(id=${event.id})}` | `khr`, `reason`, `usd` |
| `event/cash.html` | `POST @{/events/{id}/cash/count-notes(id=${event.id})}` | `reason`, `|${#strings.toLowerCase(currency)}Notes[${denom}]|`, `|${#strings.toLowerCase(currency)}Other|` |
| `event/cash.html` | `POST @{/events/{id}/cash/handover(id=${event.id})}` | `amount`, `currency`, `destinationAccount`, `destinationShift`, `key`, `reason`, `recipient`, `sourceAccount` |
| `event/cash.html` | `POST @{/events/{id}/cash/accounts(id=${event.id})}` | `custodian`, `name` |
| `event/cash.html` | `POST @{/events/{e}/cash/recovery(e=${event.id})}` | `custodian`, `khr`, `reason`, `shift`, `usd` |
| `event/cash.html` | `POST @{/events/{id}/cash/handover/acknowledge(id=${event.id})}` | `id` |
| `event/cash.html` | `POST @{/events/{e}/cash/handover/cancel(e=${event.id})}` | `id`, `reason` |
| `event/decision-policies.html` | `POST @{/events/{e}/approvals/policies(e=${eid})}` | `kind`, `mode`, `reviewers` |
| `event/digital-entry.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/expense-search.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/export-jobs.html` | `POST @{/events/{e}/reports/exports(e=${eventId})}` | `key` |
| `event/files.html` | `POST @{/events/{e}/files/{k}/{t}/remove(e=${event.id},k=${kind},t=${target})}` | `id` |
| `event/files.html` | `POST @{/events/{e}/files/{k}/{t}(e=${event.id},k=${kind},t=${target})}` | `caption`, `file`, `redactions` |
| `event/gift-detail.html` | `POST @{/events/{id}/adjustments/request(id=${event.id})}` | `gift`, `key`, `payment` |
| `event/gift-detail.html` | `POST @{/events/{e}/amendments/request(e=${event.id})}` | `amount`, `direction`, `gift`, `payment`, `reason` |
| `event/gift-detail.html` | `POST @{/events/{e}/adjustments/revise(e=${event.id})}` | `gift`, `id`, `key`, `revisionReason` |
| `event/gift-detail.html` | `POST @{/events/{e}/adjustments/cancel(e=${event.id})}` | `gift`, `id`, `reason` |
| `event/gift-detail.html` | `POST @{/events/{id}/adjustments/execute(id=${event.id})}` | `gift`, `id`, `reference` |
| `event/gift-detail.html` | `POST @{/events/{e}/adjustments/flag(e=${event.id})}` | `gift`, `id`, `reason` |
| `event/gift-detail.html` | `POST @{/events/{e}/gifts/{g}/share(e=${event.id},g=${gift.id})}` |  |
| `event/gift-detail.html` | `POST @{/events/{e}/gifts/{g}/share/revoke(e=${event.id},g=${gift.id})}` |  |
| `event/gift-detail.html` | `POST @{/events/{e}/identity/request(e=${event.id})}` | `gift`, `giver`, `groupName`, `key`, `reason`, `side`, `targetGuest`, `version` |
| `event/gifts.html` | `GET @{/events/{id}/gifts(id=${event.id})}` |  |
| `event/group-preview.html` | `POST @{/events/{e}/guests/groups/commit(e=${event.id})}` | `key` |
| `event/groups.html` | `POST @{/events/{e}/groups/defaults(e=${event.id})}` |  |
| `event/groups.html` | `POST @{/events/{e}/groups/{id}/settings(e=${event.id},id=${g.id})}` | `archived`, `description`, `displayOrder`, `nameKm`, `side` |
| `event/groups.html` | `POST @{/events/{e}/relationships(e=${event.id})}` | `label` |
| `event/guest-detail.html` | `POST @{/events/{e}/guests/{g}/details(e=${event.id},g=${guest.id})}` | `address`, `alternateName`, `company`, `note`, `relationship` |
| `event/guest-import.html` | `POST @{/events/{e}/guests/import/preview(e=${event.id})}` | `file` |
| `event/guest-import.html` | `POST @{/events/{e}/guests/import/commit(e=${event.id})}` | `job` |
| `event/guests.html` | `POST @{/events/{e}/attendance/scan(e=${event.id})}` | `code` |
| `event/guests.html` | `GET @{/events/{id}/guests(id=${event.id})}` | `group`, `q`, `side`, `sort`, `stateCode` |
| `event/guests.html` | `POST @{/events/{event}/guests/{id}/archive(event=${event.id},id=${g.id})}` | `archive` |
| `event/guests.html` | `POST @{/events/{id}/guests/check-in(id=${event.id})}` | `actual`, `guest`, `key`, `reason`, `version` |
| `event/guests.html` | `POST @{/events/{e}/guests/groups/preview(e=${event.id})}` | `action`, `group` |
| `event/guests.html` | `POST @{/events/{id}/guests/save(id=${event.id})}` | `duplicate`, `duplicateReason`, `group`, `id`, `invited`, `name`, `phone`, `side` |
| `event/guests.html` | `POST @{/events/{id}/groups(id=${event.id})}` | `name` |
| `event/guests.html` | `POST @{/events/{event}/groups/{id}/rename(event=${event.id},id=${g.id})}` | `name` |
| `event/guests.html` | `POST @{/events/{event}/groups/{id}/delete(event=${event.id},id=${g.id})}` |  |
| `event/guests.html` | `POST @{/events/{id}/guests/import(id=${event.id})}` | `content` |
| `event/handover-receipt.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/invitations.html` | `POST @{/events/{e}/invitations/publish(e=${event.id})}` | `accent`, `deadline`, `heading`, `hosts`, `message`, `photoConsent`, `photos`, `publicStory`, `scheduled`, `startTime`, `storyConsent`, `theme`, `venue` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/unpublish(e=${event.id})}` |  |
| `event/invitations.html` | `POST @{/events/{e}/invitations/payment-instructions(e=${event.id})}` | `account`, `consent`, `identifier` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/payment-instructions/withdraw(e=${event.id})}` |  |
| `event/invitations.html` | `GET current page` | `q`, `status` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/{g}/consent(e=${event.id},g=${g.id})}` | `agreed`, `email`, `source` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/{g}/send(e=${event.id},g=${g.id})}` | `key`, `reminder` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/{g}/share(e=${event.id},g=${g.id})}` |  |
| `event/invitations.html` | `POST @{/events/{e}/invitations/{g}/telegram(e=${event.id},g=${g.id})}` | `agreed` |
| `event/invitations.html` | `POST @{/events/{e}/invitations/{g}/revoke(e=${event.id},g=${g.id})}` |  |
| `event/invitations.html` | `POST @{/events/{e}/rsvp/{g}/update(e=${event.id},g=${g.id})}` | `note`, `people`, `response` |
| `event/item-custody.html` | `GET current page` |  |
| `event/item-custody.html` | `GET current page` |  |
| `event/item-custody.html` | `POST @{/events/{e}/items/custody/{id}(e=${event.id},id=${r.id})}` | `outcome` |
| `event/item-custody.html` | `POST @{/events/{e}/items/custody/{id}(e=${event.id},id=${r.id})}` | `outcome`, `reason` |
| `event/item-custody.html` | `POST @{/events/{e}/items/custody/{id}(e=${event.id},id=${r.id})}` | `outcome`, `reason` |
| `event/item-transfer-form.html` | `POST @{/events/{e}/items/custody(e=${event.id})}` | `item`, `key`, `kind`, `location`, `quantity`, `reason`, `recipient` |
| `event/items.html` | `GET current page` | `category`, `q`, `status` |
| `event/items.html` | `POST @{/events/{id}/items(id=${event.id})}` | `category`, `currency`, `description`, `estimatedAmount`, `item`, `location`, `quantity`, `reason`, `status`, `valuationDate`, `valuationSource`, `version` |
| `event/items.html` | `POST @{/events/{e}/items/categories(e=${event.id})}` | `khmer`, `name`, `unit` |
| `event/items.html` | `POST @{/events/{e}/items/categories(e=${event.id})}` | `active`, `id`, `khmer`, `name`, `unit` |
| `event/journal.html` | `GET current page` | `cashier`, `currency`, `from`, `kind`, `method`, `q`, `sourceId`, `state`, `station`, `through` |
| `event/overview.html` | `POST @{/events/{id}/readiness(id=${event.id})}` | `backup`, `evidence`, `verification` |
| `event/overview.html` | `POST @{/events/{id}/status(id=${event.id})}` | `next`, `reason` |
| `event/overview.html` | `POST @{/events/{id}/status(id=${event.id})}` | `next`, `reason` |
| `event/overview.html` | `POST @{/events/{id}/edit(id=${event.id})}` | `auditReason`, `bride`, `date`, `fx`, `groom`, `name`, `venue` |
| `event/overview.html` | `POST @{/events/{id}/ownership/{transfer}(id=${event.id},transfer=${t.id})}` | `action`, `password` |
| `event/paper-intake.html` | `POST @{/events/{e}/paper-intake(e=${event.id})}` | `code`, `fx`, `guest`, `item`, `khr`, `usd` |
| `event/paper-intake.html` | `POST @{/events/{e}/paper-intake/{i}/review(e=${event.id},i=${r.id})}` | `decision`, `existingGift`, `note` |
| `event/paper-intake.html` | `POST @{/events/{e}/paper-intake/{i}/post(e=${event.id},i=${r.id})}` |  |
| `event/planning-reviews.html` | `POST @{/events/{e}/planning/review-policy(e=${event.id})}` | `${'order_'+u.id}`, `mode`, `reviewer` |
| `event/planning-reviews.html` | `POST @{/events/{e}/planning/review-withdrawal(e=${event.id})}` | `id`, `reason`, `type` |
| `event/planning.html` | `POST @{/events/{e}/planning/policy(e=${event.id})}` | `block` |
| `event/planning.html` | `POST @{/events/{e}/planning/category(e=${event.id})}` | `name` |
| `event/planning.html` | `POST @{/events/{id}/planning/budgets(id=${event.id})}` | `amount`, `category`, `currency`, `effectiveFrom`, `effectiveUntil`, `reason` |
| `event/planning.html` | `POST @{/events/{id}/planning/expenses(id=${event.id})}` | `amount`, `category`, `currency`, `date`, `description`, `due`, `intent`, `invoice`, `vendor` |
| `event/planning.html` | `POST @{/events/{id}/planning/review(id=${event.id})}` | `approve`, `id`, `type` |
| `event/planning.html` | `POST @{/events/{id}/planning/expenses/state(id=${event.id})}` | `expense`, `next` |
| `event/planning.html` | `POST @{/events/{id}/planning/review(id=${event.id})}` | `approve`, `id`, `note`, `type` |
| `event/planning.html` | `POST @{/events/{id}/planning/payments(id=${event.id})}` | `amount`, `expense`, `method`, `reference` |
| `event/planning.html` | `POST @{/events/{id}/planning/returns(id=${event.id})}` | `amount`, `expense`, `reason`, `reference` |
| `event/planning.html` | `POST @{/events/{e}/planning/vendors/reuse(e=${event.id})}` | `vendor` |
| `event/planning.html` | `POST @{/events/{id}/planning/vendors(id=${event.id})}` | `address`, `category`, `contact`, `name`, `notes` |
| `event/planning.html` | `POST @{/events/{e}/planning/quotes/{q}/contract(e=${event.id},q=${r.id})}` | `deposit`, `signed` |
| `event/planning.html` | `POST @{/events/{e}/planning/quotes/{q}/deliverables(e=${event.id},q=${r.id})}` | `evidence`, `id` |
| `event/planning.html` | `POST @{/events/{e}/planning/quotes/{q}/deliverables(e=${event.id},q=${r.id})}` | `description`, `due` |
| `event/planning.html` | `POST @{/events/{id}/planning/quotes/select(id=${event.id})}` | `contract`, `quote`, `reason` |
| `event/planning.html` | `POST @{/events/{e}/planning/quotes/{q}/expense(e=${event.id},q=${r.id})}` | `due` |
| `event/planning.html` | `POST @{/events/{id}/planning/quotes/accept(id=${event.id})}` | `evidence`, `quote` |
| `event/planning.html` | `POST @{/events/{id}/planning/quotes(id=${event.id})}` | `amount`, `currency`, `scope`, `terms`, `validUntil`, `vendor` |
| `event/planning.html` | `GET @{/events/{id}/planning/export(id=${event.id})}` | `category`, `end`, `start`, `status`, `vendor` |
| `event/rates.html` | `POST @{/events/{id}/rates(id=${event.id})}` | `effective`, `fx`, `source` |
| `event/rates.html` | `GET current page` | `from`, `through` |
| `event/rates.html` | `POST @{/events/{id}/rates/{rate}/cancel(id=${event.id},rate=${r.id})}` | `reason` |
| `event/receipt.html` | `GET @{/events/{id}/gifts/{gift}/receipts/{version}/download(id=${event.id},gift=${receipt.gift_id},version=${receipt.version})}` | `paper` |
| `event/record.html` | `GET @{/events/{id}/record(id=${event.id})}` | `q` |
| `event/record.html` | `POST @{/events/{id}/record/guest(id=${event.id})}` | `name`, `side` |
| `event/record.html` | `POST @{/events/{id}/record(id=${event.id})}` | `another`, `cashKhr`, `cashUsd`, `digitalKhr`, `digitalUsd`, `guest`, `item`, `itemCategory`, `itemQuantity`, `itemUnit`, `key`, `khrAccount`, `method`, `note`, `refKhr`, `refUsd`, `usdAccount` |
| `event/report-catalog.html` | `GET @{/events/{e}/reports/catalog(e=${event.id})}` | `report` |
| `event/reports.html` | `GET @{/events/{id}/reports(id=${event.id})}` |  |
| `event/reports.html` | `POST @{/events/{id}/reports/review(id=${event.id})}` | `auditCutoff`, `ledgerCutoff`, `request` |
| `event/reports.html` | `POST @{/events/{e}/amendments/review(e=${event.id})}` | `approve`, `id`, `reason` |
| `event/roles.html` | `POST @{/events/{id}/roles(id=${event.id})}` | `description`, `grants`, `id`, `name` |
| `event/roles.html` | `POST @{/events/{id}/roles/copy(id=${event.id})}` | `name`, `sourceRole` |
| `event/roles.html` | `POST @{/events/{id}/roles/deactivate(id=${event.id})}` | `id` |
| `event/roles.html` | `POST @{/events/{id}/roles(id=${event.id})}` | `description`, `grants`, `name` |
| `event/roles.html` | `POST @{/events/{id}/roles/assign(id=${event.id})}` | `member`, `role` |
| `event/roles.html` | `GET @{/events/{id}/roles(id=${event.id})}` | `member`, `module` |
| `event/seating-print.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/seating.html` | `POST @{/events/{e}/tables(e=${event.id})}` | `capacity`, `name`, `side`, `vip`, `zone` |
| `event/seating.html` | `POST @{/events/{e}/tables(e=${event.id})}` | `capacity`, `id`, `name`, `side`, `vip`, `zone` |
| `event/seating.html` | `POST @{/events/{e}/tables/{t}/remove(e=${event.id},t=${t.id})}` |  |
| `event/seating.html` | `GET current page` | `q`, `unassigned` |
| `event/seating.html` | `POST @{/events/{e}/seating/assign(e=${event.id})}` | `guest`, `seats`, `tableId` |
| `event/setup.html` | `POST @{/events/{id}/setup/settings(id=${event.id})}` | `address`, `currency`, `end`, `expected`, `khr`, `locale`, `scheduledStations`, `start`, `usd` |
| `event/setup.html` | `POST @{/events/{id}/setup/profile(id=${event.id})}` | `brideKm`, `groomKm`, `host`, `parents`, `story` |
| `event/setup.html` | `POST @{/events/{id}/setup/fields(id=${event.id})}` | `field`, `value` |
| `event/setup.html` | `POST @{/events/{id}/setup/schedule/remove(id=${event.id})}` | `id` |
| `event/setup.html` | `POST @{/events/{id}/setup/schedule(id=${event.id})}` | `end`, `notes`, `staff`, `start`, `station` |
| `event/setup.html` | `POST @{/events/{id}/duplicate(id=${event.id})}` | `date`, `name` |
| `event/shift-receipts.html` | Read-only view / linked actions; see template and route inventory | No form |
| `event/station-form.html` | `POST @{/events/{id}/stations/save(id=${event.id})}` | `bank`, `cash`, `code`, `enabled`, `id`, `location`, `name`, `qr`, `side` |
| `event/stations.html` | `GET current page` |  |
| `event/stations.html` | `GET current page` |  |
| `event/tasks.html` | `POST @{/events/{id}/tasks/status(id=${event.id})}` | `status`, `task` |
| `event/tasks.html` | `POST @{/events/{id}/tasks/comment(id=${event.id})}` | `body`, `task` |
| `event/tasks.html` | `POST @{/events/{e}/tasks/{t}/checklist(e=${event.id},t=${t.id})}` | `done`, `item` |
| `event/tasks.html` | `POST @{/events/{e}/tasks/{t}/checklist(e=${event.id},t=${t.id})}` | `label` |
| `event/tasks.html` | `POST @{/events/{e}/tasks/{k}/edit(e=${event.id},k=${t.id})}` | `assignee`, `details`, `due`, `milestone`, `prerequisite`, `priority`, `start`, `title` |
| `event/tasks.html` | `POST @{/events/{e}/tasks/{t}/archive(e=${event.id},t=${t.id})}` |  |
| `event/tasks.html` | `POST @{/events/{id}/tasks(id=${event.id})}` | `assignee`, `details`, `due`, `milestone`, `prerequisite`, `priority`, `start`, `title` |
| `event/tasks.html` | `POST @{/events/{id}/tasks/milestones/{m}(id=${event.id},m=${m.id})}` | `archive`, `due`, `name`, `owner` |
| `event/tasks.html` | `POST @{/events/{id}/tasks/milestones(id=${event.id})}` | `due`, `name`, `owner` |
| `event/team.html` | `POST @{/events/{id}/team/add(id=${event.id})}` | `email`, `role` |
| `event/team.html` | `POST @{/events/{id}/team/{user}/role(id=${event.id},user=${r.user_id})}` | `expected`, `role` |
| `event/team.html` | `POST @{/events/{id}/team/remove(id=${event.id})}` | `user` |
| `event/team.html` | `POST @{/events/{id}/stations(id=${event.id})}` | `name` |
| `event/team.html` | `POST @{/events/{event}/stations/{id}/rename(event=${event.id},id=${s.id})}` | `name` |
| `event/team.html` | `POST @{/events/{event}/stations/{id}/delete(event=${event.id},id=${s.id})}` |  |
| `event/team.html` | `GET current page` | `q` |
| `event/team.html` | `POST @{/events/{id}/team/invite(id=${event.id})}` | `email`, `role` |
| `event/team.html` | `POST @{/events/{id}/team/invitations/revoke(id=${event.id})}` | `invite` |
| `event/team.html` | `POST @{/events/{id}/team/ownership(id=${event.id})}` | `password`, `reason`, `recipient` |
| `fragments/adjustment.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/admin-sidebar.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/alerts.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/auth-layout.html` | `POST @{/language}` | `locale`, `page` |
| `fragments/event-nav.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/footer.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/gift-filters.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/header.html` | `POST @{/language}` | `locale`, `page` |
| `fragments/header.html` | `POST @{/logout}` |  |
| `fragments/layout.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/presentation.html` | `POST @{/profile/presentation}` | `contrast`, `dates`, `large`, `numbers`, `reduced` |
| `fragments/readiness.html` | `POST @{/events/{id}/readiness/tasks(id=${event.id})}` | `assignee`, `check`, `due` |
| `fragments/shift-custody.html` | `POST @{/events/{event}/cash/counts/{count}/receive(event=${event.id},count=${c.count_id})}` | `received` |
| `fragments/shift-custody.html` | `POST @{/events/{event}/cash/counts/{count}/retain(event=${event.id},count=${c.count_id})}` | `reason`, `retained` |
| `fragments/sidebar.html` | Read-only view / linked actions; see template and route inventory | No form |
| `fragments/task-schedule.html` | `GET @{/events/{e}/tasks(e=${event.id})}` | `date`, `overdueOnly`, `period`, `state` |
| `fragments/task-schedule.html` | `POST @{/events/{e}/tasks/milestones/{id}/schedule(e=${event.id},id=${m.id})}` | `prerequisite`, `start` |
| `fragments/task-schedule.html` | `POST @{/events/{e}/tasks/milestones/{id}/complete(e=${event.id},id=${m.id})}` | `complete` |
| `fragments/transfer-replacement.html` | `POST @{/events/{e}/payments/{p}/replace(e=${event.id},p=${r.id})}` | `account`, `amount`, `currency`, `gift`, `key`, `method`, `reason`, `reference` |
| `fragments/workspace-brand.html` | `POST @{/workspaces/{id}/branding(id=${space.id})}` | `brand`, `business`, `logo`, `remove` |
| `public/about.html` | Read-only view / linked actions; see template and route inventory | No form |
| `public/contact.html` | `POST @{/contact}` | `email`, `message`, `name`, `subject`, `website` |
| `public/home.html` | Read-only view / linked actions; see template and route inventory | No form |
| `public/invitation.html` | `POST @{/invite/{t}/language(t=${token})}` | `locale` |
| `public/invitation.html` | `POST @{/invite/{t}/received(t=${token})}` |  |
| `public/invitation.html` | `POST @{/invite/{t}/rsvp(t=${token})}` | `note`, `people`, `response` |
| `public/invitation.html` | `POST @{/invite/{t}/unsubscribe(t=${token})}` |  |
| `public/page.html` | `GET current page` | `q` |
| `public/pricing.html` | Read-only view / linked actions; see template and route inventory | No form |
| `public/shared-receipt.html` | `POST @{/language}` | `locale`, `page` |
| `public/shared-receipt.html` | `POST @{/shared-receipt}` | `code` |
| `settings/master.html` | `POST @{/admin/master-data}` | `active`, `code`, `en`, `kind`, `km` |
| `settings/preferences.html` | `POST ${path}` | `setting`, `value` |
| `settings/preferences.html` | `POST ${path}` | `confirmed`, `reset`, `setting` |
| `settings/preferences.html` | `POST @{/events/{e}/settings/financial(e=${scope.id})}` | `countReview`, `prefix` |
| `settings/preferences.html` | `POST @{/events/{e}/settings/financial(e=${scope.id})}` | `confirmed`, `reset` |
| `settings/preferences.html` | `POST @{/events/{e}/settings/presets(e=${scope.id})}` |  |
| `workspace/billing.html` | `GET @{/workspaces/{id}/billing/preview(id=${space.id})}` | `plan`, `promotion` |
| `workspace/billing.html` | `POST @{/workspaces/{id}/billing/cancel(id=${space.id})}` | `confirm` |
| `workspace/detail.html` | `GET @{/workspaces/{id}(id=${space.id})}` | `event` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/profile(id=${space.id})}` | `address`, `contact`, `currency`, `locale`, `name` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/member(id=${space.id})}` | `action`, `member` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/invite(id=${space.id})}` | `email`, `role` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/revoke(id=${space.id})}` | `invite` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/archive(id=${space.id})}` |  |
| `workspace/detail.html` | `POST @{/workspaces/{id}/transfer(id=${space.id})}` | `password`, `recipient` |
| `workspace/detail.html` | `POST @{/workspaces/{id}/transfer/decide(id=${space.id})}` | `decision`, `transfer` |
| `workspace/history-versions.html` | Read-only view / linked actions; see template and route inventory | No form |
| `workspace/history.html` | `GET current page` | `currency`, `direction`, `end`, `method`, `person`, `q`, `start`, `type`, `year` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/entries/{key}/revise(id=${space.id},key=${e.id})}` | `amount`, `ceremony`, `contact`, `currency`, `date`, `direction`, `method`, `notes`, `occasion`, `provenance`, `reason` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/archive(id=${space.id})}` | `entry`, `reason` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/contacts(id=${space.id})}` | `khmerName`, `name`, `notes`, `phone`, `relationship` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/entries(id=${space.id})}` | `amount`, `ceremony`, `contact`, `currency`, `date`, `direction`, `method`, `notes`, `occasion`, `provenance` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/link(id=${space.id})}` | `contact`, `event`, `guest` |
| `workspace/history.html` | `GET @{/workspaces/{id}/history/export(id=${space.id})}` | `currency`, `direction`, `year` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/import(id=${space.id})}` | `file` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/reminders(id=${space.id})}` | `contact`, `day`, `occasion` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/contacts/link(id=${space.id})}` | `alias`, `canonical`, `reason` |
| `workspace/history.html` | `POST @{/workspaces/{id}/history/contacts/link(id=${space.id})}` | `alias`, `reason` |
| `workspace/index.html` | `POST @{/workspaces/invitations/{id}(id=${i.id})}` | `accept`, `code` |
| `workspace/index.html` | `POST @{/workspaces}` | `currency`, `kind`, `locale`, `name` |
| `workspace/invoice.html` | `POST @{/workspaces/{s}/billing/scheduled/{id}/withdraw(s=${invoice.workspace_id},id=${invoice.id})}` |  |
| `workspace/quote.html` | `POST ${term==null} ? @{/workspaces/{id}/billing/subscribe(id=${spaceId})} : @{/workspaces/{id}/billing/schedule(id=${spaceId})}` | `consent`, `effective`, `plan`, `preceding`, `promotion`, `requestKey`, `total` |
| `workspace/quote.html` | `POST @{/workspaces/{id}/billing/trial(id=${spaceId})}` | `consent`, `plan`, `requestKey` |
| `workspace/roles.html` | `POST @{/workspaces/{id}/member(id=${space.id})}` | `action`, `member` |

## Authorization and constraints

The dashboard selects events through wedding ownership or event membership, not a direct app_user-to-every-record assumption. Guests belong to events; gifts reference scoped guests; payments reference scoped gifts and optionally shifts. Workspaces have their own memberships. Delegated financial read roles do not grant write access. Existing services enforce valid statuses, event lifecycle, monetary precision, versions and maker/checker requirements. See PERMISSION-MATRIX.md, BUSINESS-RULES.md and the SQL/catalog inventory for exact definitions.

## Proposed minimal extension

One new event_memory table, linked to wedding and app_user. wedding.owner_id determines access; uploaded_by records attribution. Do not reuse financial evidence blobs for private videos. Store original filename, random storage key, allowed MIME/media kind, byte size, caption, version, upload time and removal tombstone; use private filesystem storage for the bytes. No albums or public sharing are introduced. Current event ownership governs access, including after an approved ownership transfer. New APIs: list, upload, authorized media retrieval, caption update and removal. All mutations use existing Spring Security CSRF protection and audit history.

Production compatibility remains unverified until the real database schema/history can be read. Isolated migration and integration results are not a claim that V129 has run on the user database.
