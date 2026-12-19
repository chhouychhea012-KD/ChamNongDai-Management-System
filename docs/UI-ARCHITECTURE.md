# UI architecture analysis

## Source inventory

99 SQL migrations; 142 CREATE TABLE declarations; 36 MVC controllers. These are source findings, not a live database inventory.

## Tables declared by migrations

| Table | Introduced in |
|---|---|
| `app_user` | `V1__schema.sql` |
| `wedding` | `V1__schema.sql` |
| `event_member` | `V1__schema.sql` |
| `guest_group` | `V1__schema.sql` |
| `guest` | `V1__schema.sql` |
| `station` | `V1__schema.sql` |
| `cashier_shift` | `V1__schema.sql` |
| `gift` | `V1__schema.sql` |
| `payment` | `V1__schema.sql` |
| `gift_item` | `V1__schema.sql` |
| `adjustment` | `V1__schema.sql` |
| `ledger_entry` | `V1__schema.sql` |
| `cash_movement` | `V1__schema.sql` |
| `handover` | `V1__schema.sql` |
| `audit_log` | `V1__schema.sql` |
| `workspace` | `V3__workspaces_and_ceremonies.sql` |
| `workspace_member` | `V3__workspaces_and_ceremonies.sql` |
| `workspace_invite` | `V3__workspaces_and_ceremonies.sql` |
| `workspace_audit` | `V3__workspaces_and_ceremonies.sql` |
| `ceremony_type` | `V3__workspaces_and_ceremonies.sql` |
| `family_contact` | `V4__planning_and_private_history.sql` |
| `historical_gift` | `V4__planning_and_private_history.sql` |
| `plan_vendor` | `V4__planning_and_private_history.sql` |
| `budget_allocation` | `V4__planning_and_private_history.sql` |
| `plan_expense` | `V4__planning_and_private_history.sql` |
| `expense_payment` | `V4__planning_and_private_history.sql` |
| `plan_task` | `V4__planning_and_private_history.sql` |
| `user_notice` | `V4__planning_and_private_history.sql` |
| `notice_outbox` | `V5__notification_outbox.sql` |
| `event_read_permission` | `V6__delegated_event_reads.sql` |
| `event_read_role` | `V6__delegated_event_reads.sql` |
| `event_read_grant` | `V6__delegated_event_reads.sql` |
| `event_read_assignment` | `V6__delegated_event_reads.sql` |
| `workspace_transfer` | `V7__workspace_transfer_and_schedule.sql` |
| `staff_schedule` | `V7__workspace_transfer_and_schedule.sql` |
| `shift_count` | `V10__financial_workflows.sql` |
| `event_final_report` | `V10__financial_workflows.sql` |
| `event_rate_history` | `V10__financial_workflows.sql` |
| `gift_receipt` | `V11__receipt_versions.sql` |
| `custody_account` | `V12__internal_cash_custody.sql` |
| `custody_movement` | `V12__internal_cash_custody.sql` |
| `receiving_account` | `V13__receiving_accounts_and_statement.sql` |
| `bank_statement_line` | `V13__receiving_accounts_and_statement.sql` |
| `shift_recovery` | `V14__shift_recovery_and_financial_amendments.sql` |
| `refund_inquiry` | `V17__refund_execution_review.sql` |
| `account_session` | `V20__platform_services.sql` |
| `account_token` | `V20__platform_services.sql` |
| `site_content` | `V20__platform_services.sql` |
| `policy_acceptance` | `V20__platform_services.sql` |
| `support_ticket` | `V20__platform_services.sql` |
| `support_note` | `V20__platform_services.sql` |
| `plan_version` | `V20__platform_services.sql` |
| `mfa_recovery` | `V21__account_second_factor.sql` |
| `billing_promotion` | `V22__workspace_billing.sql` |
| `billing_invoice` | `V22__workspace_billing.sql` |
| `billing_payment` | `V22__workspace_billing.sql` |
| `promotion_redemption` | `V22__workspace_billing.sql` |
| `workspace_subscription` | `V22__workspace_billing.sql` |
| `platform_setting_history` | `V23__profile_and_platform_settings.sql` |
| `attendance_history` | `V30__guest_operations.sql` |
| `invitation_page` | `V30__guest_operations.sql` |
| `personal_invitation` | `V30__guest_operations.sql` |
| `rsvp_history` | `V30__guest_operations.sql` |
| `seating_table` | `V30__guest_operations.sql` |
| `seat_assignment` | `V30__guest_operations.sql` |
| `guest_import` | `V30__guest_operations.sql` |
| `guest_import_row` | `V30__guest_operations.sql` |
| `guest_relationship` | `V31__guest_relationships.sql` |
| `invitation_draft` | `V33__invitation_revisions_and_guest_import_groups.sql` |
| `invitation_revision` | `V33__invitation_revisions_and_guest_import_groups.sql` |
| `invitation_delivery` | `V34__guest_history_and_delivery.sql` |
| `family_guest_link` | `V40__family_links_and_item_inventory.sql` |
| `history_revision` | `V40__family_links_and_item_inventory.sql` |
| `item_history` | `V40__family_links_and_item_inventory.sql` |
| `vendor_quote` | `V41__vendor_quotes_and_task_milestones.sql` |
| `task_milestone` | `V41__vendor_quotes_and_task_milestones.sql` |
| `task_comment` | `V41__vendor_quotes_and_task_milestones.sql` |
| `private_image` | `V42__private_evidence.sql` |
| `currency_definition` | `V43__ceremony_operating_settings.sql` |
| `readiness_attestation` | `V44__readiness_history.sql` |
| `receipt_share` | `V45__receipt_access_and_ceremony_fields.sql` |
| `ceremony_field` | `V45__receipt_access_and_ceremony_fields.sql` |
| `ceremony_field_value` | `V45__receipt_access_and_ceremony_fields.sql` |
| `event_item_category` | `V45__receipt_access_and_ceremony_fields.sql` |
| `contact_alias` | `V46__family_archives_and_reminders.sql` |
| `family_import` | `V46__family_archives_and_reminders.sql` |
| `family_reminder` | `V46__family_archives_and_reminders.sql` |
| `expense_return` | `V47__expense_returns.sql` |
| `report_export_job` | `V48__private_export_jobs.sql` |
| `staff_invitation` | `V50__staff_invitations.sql` |
| `notice_preference` | `V51__notification_channels.sql` |
| `notice_delivery` | `V51__notification_channels.sql` |
| `task_check` | `V52__task_planning.sql` |
| `planning_category` | `V54__vendor_and_budget_controls.sql` |
| `contract_deliverable` | `V54__vendor_and_budget_controls.sql` |
| `paper_intake` | `V55__emergency_paper_intake.sql` |
| `contact_alias_history` | `V56__family_book_details.sql` |
| `ceremony_group_default` | `V57__ceremony_defaults.sql` |
| `invitation_destination` | `V60_1__invitation_payment_instructions.sql` |
| `attendance_request` | `V60_2__attendance_request_keys.sql` |
| `invitation_draft_image` | `V60__invitation_gallery.sql` |
| `invitation_revision_image` | `V60__invitation_gallery.sql` |
| `gift_identity_request` | `V61__gift_report_filters_and_revisions.sql` |
| `rate_cancellation` | `V63__stations_and_effective_rates.sql` |
| `shift_custody_receipt` | `V65__shift_custody.sql` |
| `shift_custody_withdrawal` | `V65__shift_custody.sql` |
| `admin_grant_change` | `V70__delegated_administration.sql` |
| `maintenance_window` | `V72__maintenance_windows.sql` |
| `item_transfer` | `V74__acknowledged_item_custody.sql` |
| `item_transfer_decision` | `V74__acknowledged_item_custody.sql` |
| `planning_review_policy` | `V78__planning_review_policies.sql` |
| `planning_review_request` | `V78__planning_review_policies.sql` |
| `planning_review_decision` | `V78__planning_review_policies.sql` |
| `planning_review_withdrawal` | `V78__planning_review_policies.sql` |
| `platform_logo` | `V83__platform_brand_assets.sql` |
| `task_assignment_history` | `V87__task_milestone_schedule.sql` |
| `workspace_brand_profile` | `V89__workspace_brand_profile.sql` |
| `payment_replacement` | `V91__digital_line_corrections.sql` |
| `legacy_payment_match` | `V91__digital_line_corrections.sql` |
| `billing_refund` | `V92__confirmed_billing_refunds.sql` |
| `bank_qr_asset` | `V99__verified_bank_qr.sql` |
| `bank_qr_decision` | `V99__verified_bank_qr.sql` |
| `bank_qr_publication` | `V99__verified_bank_qr.sql` |
| `event_audit_access` | `V100__event_audit_reads.sql` |
| `event_owner_transfer` | `V105__protected_event_owner_transfer.sql` |
| `profile_redaction` | `V108__closed_profile_redaction.sql` |
| `display_setting_change` | `V110__scoped_settings_history.sql` |
| `review_change_request` | `V111__review_change_requests.sql` |
| `review_change_submission` | `V111__review_change_requests.sql` |
| `event_required_field` | `V113__event_template_options.sql` |
| `master_preset` | `V114__approved_master_data_and_financial_policy.sql` |
| `master_preset_revision` | `V114__approved_master_data_and_financial_policy.sql` |
| `event_financial_preset` | `V114__approved_master_data_and_financial_policy.sql` |
| `event_policy_revision` | `V114__approved_master_data_and_financial_policy.sql` |
| `private_image_purge` | `V120__private_image_retention.sql` |
| `event_decision_policy` | `V125__domain_review_policy.sql` |
| `event_decision_target` | `V125__domain_review_policy.sql` |
| `event_decision_vote` | `V125__domain_review_policy.sql` |
| `event_decision_return` | `V125__domain_review_policy.sql` |
| `account_phone_change` | `V126__verified_profile_phone.sql` |
| `notice_subscription` | `V128__consented_notice_channels.sql` |
| `external_notice_delivery` | `V128__consented_notice_channels.sql` |

## Relationships and business constraints

See [Database ERD](DATABASE-ERD.md), [business rules](BUSINESS-RULES.md) and each versioned SQL file. Foreign keys scope guests, payments, shifts and ledger entries to their event; append-only triggers protect financial and audit history. Subsequent migrations add lifecycle, version and independent-review constraints.

## Existing HTTP routes

The complete method/path/controller inventory is [ROUTES.md](ROUTES.md). These are primarily server-rendered MVC pages and form submissions; download, QR/image and gift-capture responses are specialized responses, not a general SPA REST API.

## Controller coverage

- `AdminController`: 29 mapping declarations.
- `AnalyticsController`: 1 mapping declarations.
- `AuditEvidenceController`: 2 mapping declarations.
- `BankQrController`: 7 mapping declarations.
- `BillingController`: 13 mapping declarations.
- `BrandingController`: 3 mapping declarations.
- `CashHistoryController`: 3 mapping declarations.
- `CeremonyController`: 12 mapping declarations.
- `DashboardController`: 15 mapping declarations.
- `DecisionPolicyController`: 1 mapping declarations.
- `EventAuditController`: 2 mapping declarations.
- `EventController`: 72 mapping declarations.
- `EventRoleController`: 4 mapping declarations.
- `ExportJobController`: 2 mapping declarations.
- `FamilyHistoryController`: 12 mapping declarations.
- `GiftCaptureController`: 4 mapping declarations.
- `GuestOperationsController`: 40 mapping declarations.
- `InvitationController`: 6 mapping declarations.
- `ItemController`: 5 mapping declarations.
- `NoticeSettingsController`: 4 mapping declarations.
- `NotificationController`: 4 mapping declarations.
- `OperationsReportController`: 2 mapping declarations.
- `PaperIntakeController`: 3 mapping declarations.
- `PhoneChangeController`: 3 mapping declarations.
- `PlanningController`: 34 mapping declarations.
- `PrivateImageController`: 5 mapping declarations.
- `ProfileRetentionController`: 2 mapping declarations.
- `PublicController`: 13 mapping declarations.
- `ReceiptShareController`: 4 mapping declarations.
- `ReviewInboxController`: 7 mapping declarations.
- `RoleDirectoryController`: 4 mapping declarations.
- `ScopedSettingsController`: 6 mapping declarations.
- `SecondFactorController`: 4 mapping declarations.
- `ShiftReceiptController`: 2 mapping declarations.
- `StaffInvitationController`: 3 mapping declarations.
- `WorkspaceController`: 13 mapping declarations.

## Existing structure and architecture

- `controller/`: 36 Spring MVC controllers; page models, form submissions, redirects and downloads.
- `security/`: Spring Security form login, sessions, CSRF, access checks and MFA.
- `service/`: domain operations, transaction boundaries, independent review, reporting and external adapters.
- `repository/Store.java`: custom JdbcTemplate access. No JPA and no SPA API layer.
- `resources/templates/`: 112 Thymeleaf files, including 92 pages and 20 reusable fragments in the refreshed inventory.
- `resources/static/`: bundled Bootstrap, Public Sans, Battambang, CSS, JavaScript and brand assets.
- `resources/messages*.properties`: existing English and Khmer translations.
- `resources/db/migration/`: 99 Flyway migrations, version numbers V1 through V128 with gaps.
- `src/test/`: Java domain and permission tests plus Python HTTP/browser acceptance checks.

## Roles and data boundaries

Platform: CLIENT, ADMIN and SUPER_ADMIN. Workspace: owner, administrator and member.
Event: OWNER, MANAGER, FINANCE, CASHIER, RECEPTION, VIEWER and FAMILY_MEMBER.
An invitation recipient uses scoped tokens rather than staff permissions.
`Access`, `EventPageContext`, security filters and domain services enforce the boundaries.
Platform administration does not itself grant event financial access.

Cashiers need an eligible open shift to receive cash. Digital payments remain pending
until independent review. USD cents and whole KHR are kept separately. Historical rate
snapshots, submission keys, versions, immutable ledger history and review constraints
must survive every presentation change. Guest attendance is independent of gifts.

## Frontend and navigation plan

Retain Thymeleaf fragments, local Bootstrap and JavaScript enhancements; no frontend
framework, new REST endpoints or database migrations are needed for this redesign.
Use burgundy actions, ivory backgrounds, subtle gold, clear type and reusable surfaces.
Honor explicit operator palettes and user contrast, large-text and motion preferences.

| Area | Existing pages and navigation |
|---|---|
| Public | Home, About, Features, Plans, Help/FAQ, Contact, published policies |
| Account | Sign in, registration, recovery/reset, verification, MFA, profile/settings |
| Workspace | My weddings, create event, calendar, workspaces, review inbox, notifications |
| Event essentials | Overview, guests, record gift and gift book, subject to grants |
| Gifts and cash | Paper intake, cash control, approvals and item custody |
| Planning and team | Team, budget/expenses and tasks |
| Reports and audit | Reports, analytics and audit, subject to read/export grants |
| Administration | Grouped account/support and platform operations with existing guards |

Keep task-specific screens for guests, seating, invitations, cash, bank reconciliation,
planning, family history, billing and exports. Their current links and controllers remain
the integration points. Shared style changes cover their panels, tables, filters and forms;
special public invitations and print layouts retain their separate layout architecture.

Implementation order: shared design system and navigation; public entry point; honest,
readable authentication; dashboard hierarchy and filtered empty states; grouped event
navigation; responsive, keyboard and locale verification; regression checks.

## Missing functionality and verification limits

The sign-in implementation queries `app_user.email`; phone authentication is not
implemented. A login checkbox advertised seven-day device remembrance without a
submitted field or remember-me backend. The UI now requests email and removes that
checkbox instead of claiming unsupported authentication features.

Email recovery needs configured SMTP; SMS/Telegram need operator relays; bank
transfers require independent manual confirmation; paid billing depends on configured
collection. A visual refresh cannot supply these external services. Existing feature
register statuses are not evidence of tests performed during this change.

Live schema inspection with the saved `.env` credential failed with 28P01. The table
inventory above is derived from migrations, not verified against the running database.
Do not create or modify database objects to unblock presentation work.
