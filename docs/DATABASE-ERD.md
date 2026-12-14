# Database structure

The Flyway SQL defines column types, constraints, indexes, triggers, views and backfills. Apply the migrations in numeric order. Existing event IDs and original currency postings retain their identity during the workspace migration.

| Area | Relationships |
|---|---|
| Tenancy | Account → workspace → wedding. Workspace affiliation and event membership are separate relationships. |
| Gift recording | Wedding → guest → gift → payment → ledger entry. A gift can also contain items. Original payment currency and FX rate travel with every signed posting. |
| Cash | Station → shift → cash movement. Transfers link source and destination movements. Cash counts and reviews form separate history. |
| Planning | Event → vendor, budget revisions, expenses and tasks. Approved expenses own their payment records. |
| Family history | Workspace → family contact → historical/outgoing record. Manual guest links require the contact and event to belong to the same workspace. |
| Commercial | Workspace → subscription and invoice. Each confirmed platform payment references its own invoice. |

| Migration | Tables introduced |
|---|---|
| [V1__schema.sql](../src/main/resources/db/migration/V1__schema.sql) | app_user, wedding, event_member, guest_group, guest, station, cashier_shift, gift, payment, gift_item, adjustment, ledger_entry, cash_movement, handover, audit_log |
| [V2__cashier_shift_balance.sql](../src/main/resources/db/migration/V2__cashier_shift_balance.sql) | See view, constraint or data changes in SQL. |
| [V3__workspaces_and_ceremonies.sql](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql) | workspace, workspace_member, workspace_invite, workspace_audit, ceremony_type |
| [V4__planning_and_private_history.sql](../src/main/resources/db/migration/V4__planning_and_private_history.sql) | family_contact, historical_gift, plan_vendor, budget_allocation, plan_expense, expense_payment, plan_task, user_notice |
| [V5__notification_outbox.sql](../src/main/resources/db/migration/V5__notification_outbox.sql) | notice_outbox |
| [V6__delegated_event_reads.sql](../src/main/resources/db/migration/V6__delegated_event_reads.sql) | event_read_permission, event_read_role, event_read_grant, event_read_assignment |
| [V7__workspace_transfer_and_schedule.sql](../src/main/resources/db/migration/V7__workspace_transfer_and_schedule.sql) | workspace_transfer, staff_schedule |
| [V10__financial_workflows.sql](../src/main/resources/db/migration/V10__financial_workflows.sql) | shift_count, event_final_report, event_rate_history |
| [V11__receipt_versions.sql](../src/main/resources/db/migration/V11__receipt_versions.sql) | gift_receipt |
| [V12__internal_cash_custody.sql](../src/main/resources/db/migration/V12__internal_cash_custody.sql) | custody_account, custody_movement |
| [V13__receiving_accounts_and_statement.sql](../src/main/resources/db/migration/V13__receiving_accounts_and_statement.sql) | receiving_account, bank_statement_line |
| [V14__shift_recovery_and_financial_amendments.sql](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql) | shift_recovery |
| [V15__gift_status_projection.sql](../src/main/resources/db/migration/V15__gift_status_projection.sql) | See view, constraint or data changes in SQL. |
| [V16__posting_sources_and_adjustment_keys.sql](../src/main/resources/db/migration/V16__posting_sources_and_adjustment_keys.sql) | See view, constraint or data changes in SQL. |
| [V17__refund_execution_review.sql](../src/main/resources/db/migration/V17__refund_execution_review.sql) | refund_inquiry |
| [V20__platform_services.sql](../src/main/resources/db/migration/V20__platform_services.sql) | account_session, account_token, site_content, policy_acceptance, support_ticket, support_note, plan_version |
| [V21__account_second_factor.sql](../src/main/resources/db/migration/V21__account_second_factor.sql) | mfa_recovery |
| [V22__workspace_billing.sql](../src/main/resources/db/migration/V22__workspace_billing.sql) | billing_promotion, billing_invoice, billing_payment, promotion_redemption, workspace_subscription |
| [V23__profile_and_platform_settings.sql](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql) | platform_setting_history |
| [V24__billing_terms.sql](../src/main/resources/db/migration/V24__billing_terms.sql) | See view, constraint or data changes in SQL. |
| [V30__guest_operations.sql](../src/main/resources/db/migration/V30__guest_operations.sql) | attendance_history, invitation_page, personal_invitation, rsvp_history, seating_table, seat_assignment, guest_import, guest_import_row |
| [V31__guest_relationships.sql](../src/main/resources/db/migration/V31__guest_relationships.sql) | guest_relationship |
| [V32__invitation_checkin_tokens.sql](../src/main/resources/db/migration/V32__invitation_checkin_tokens.sql) | See view, constraint or data changes in SQL. |
| [V33__invitation_revisions_and_guest_import_groups.sql](../src/main/resources/db/migration/V33__invitation_revisions_and_guest_import_groups.sql) | invitation_draft, invitation_revision |
| [V34__guest_history_and_delivery.sql](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql) | invitation_delivery |
| [V40__family_links_and_item_inventory.sql](../src/main/resources/db/migration/V40__family_links_and_item_inventory.sql) | family_guest_link, history_revision, item_history |
| [V41__vendor_quotes_and_task_milestones.sql](../src/main/resources/db/migration/V41__vendor_quotes_and_task_milestones.sql) | vendor_quote, task_milestone, task_comment |
| [V42__private_evidence.sql](../src/main/resources/db/migration/V42__private_evidence.sql) | private_image |
| [V43__ceremony_operating_settings.sql](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql) | currency_definition |
| [V44__readiness_history.sql](../src/main/resources/db/migration/V44__readiness_history.sql) | readiness_attestation |
| [V45__receipt_access_and_ceremony_fields.sql](../src/main/resources/db/migration/V45__receipt_access_and_ceremony_fields.sql) | receipt_share, ceremony_field, ceremony_field_value, event_item_category |
| [V46__family_archives_and_reminders.sql](../src/main/resources/db/migration/V46__family_archives_and_reminders.sql) | contact_alias, family_import, family_reminder |
| [V47__expense_returns.sql](../src/main/resources/db/migration/V47__expense_returns.sql) | expense_return |
| [V48__private_export_jobs.sql](../src/main/resources/db/migration/V48__private_export_jobs.sql) | report_export_job |
| [V49__audit_correlation.sql](../src/main/resources/db/migration/V49__audit_correlation.sql) | See view, constraint or data changes in SQL. |
| [V50__staff_invitations.sql](../src/main/resources/db/migration/V50__staff_invitations.sql) | staff_invitation |
| [V51__notification_channels.sql](../src/main/resources/db/migration/V51__notification_channels.sql) | notice_preference, notice_delivery |
| [V52__task_planning.sql](../src/main/resources/db/migration/V52__task_planning.sql) | task_check |
| [V53__readiness_follow_up.sql](../src/main/resources/db/migration/V53__readiness_follow_up.sql) | See view, constraint or data changes in SQL. |
| [V54__vendor_and_budget_controls.sql](../src/main/resources/db/migration/V54__vendor_and_budget_controls.sql) | planning_category, contract_deliverable |
| [V55__emergency_paper_intake.sql](../src/main/resources/db/migration/V55__emergency_paper_intake.sql) | paper_intake |
| [V56__family_book_details.sql](../src/main/resources/db/migration/V56__family_book_details.sql) | contact_alias_history |
| [V57__ceremony_defaults.sql](../src/main/resources/db/migration/V57__ceremony_defaults.sql) | ceremony_group_default |
| [V58__budget_periods_and_expense_custody.sql](../src/main/resources/db/migration/V58__budget_periods_and_expense_custody.sql) | See view, constraint or data changes in SQL. |
| [V60__invitation_gallery.sql](../src/main/resources/db/migration/V60__invitation_gallery.sql) | invitation_draft_image, invitation_revision_image |
| [V60_1__invitation_payment_instructions.sql](../src/main/resources/db/migration/V60_1__invitation_payment_instructions.sql) | invitation_destination |
| [V60_2__attendance_request_keys.sql](../src/main/resources/db/migration/V60_2__attendance_request_keys.sql) | attendance_request |
| [V61__gift_report_filters_and_revisions.sql](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql) | gift_identity_request |
| [V62__cash_count_denominations.sql](../src/main/resources/db/migration/V62__cash_count_denominations.sql) | See view, constraint or data changes in SQL. |
| [V63__stations_and_effective_rates.sql](../src/main/resources/db/migration/V63__stations_and_effective_rates.sql) | rate_cancellation |
| [V64__inventory_units_and_valuations.sql](../src/main/resources/db/migration/V64__inventory_units_and_valuations.sql) | See view, constraint or data changes in SQL. |
| [V65__shift_custody.sql](../src/main/resources/db/migration/V65__shift_custody.sql) | shift_custody_receipt, shift_custody_withdrawal |
| [V66__seating_table_side_and_vip.sql](../src/main/resources/db/migration/V66__seating_table_side_and_vip.sql) | See view, constraint or data changes in SQL. |
| [V70__delegated_administration.sql](../src/main/resources/db/migration/V70__delegated_administration.sql) | admin_grant_change |
| [V71__scheduled_plan_changes.sql](../src/main/resources/db/migration/V71__scheduled_plan_changes.sql) | See view, constraint or data changes in SQL. |
| [V72__maintenance_windows.sql](../src/main/resources/db/migration/V72__maintenance_windows.sql) | maintenance_window |
| [V74__acknowledged_item_custody.sql](../src/main/resources/db/migration/V74__acknowledged_item_custody.sql) | item_transfer, item_transfer_decision |
| [V75__workspace_invitation_codes.sql](../src/main/resources/db/migration/V75__workspace_invitation_codes.sql) | See view, constraint or data changes in SQL. |
| [V76__protected_roles_and_grants.sql](../src/main/resources/db/migration/V76__protected_roles_and_grants.sql) | See view, constraint or data changes in SQL. |
| [V77__adjustment_target_versions.sql](../src/main/resources/db/migration/V77__adjustment_target_versions.sql) | See view, constraint or data changes in SQL. |
| [V78__planning_review_policies.sql](../src/main/resources/db/migration/V78__planning_review_policies.sql) | planning_review_policy, planning_review_request, planning_review_decision, planning_review_withdrawal |
| [V79__private_variance_evidence.sql](../src/main/resources/db/migration/V79__private_variance_evidence.sql) | See view, constraint or data changes in SQL. |
| [V80__optional_plan_features.sql](../src/main/resources/db/migration/V80__optional_plan_features.sql) | See view, constraint or data changes in SQL. |
| [V81__shift_receipt_history.sql](../src/main/resources/db/migration/V81__shift_receipt_history.sql) | See view, constraint or data changes in SQL. |
| [V82__workspace_export_audit_details.sql](../src/main/resources/db/migration/V82__workspace_export_audit_details.sql) | See view, constraint or data changes in SQL. |
| [V83__platform_brand_assets.sql](../src/main/resources/db/migration/V83__platform_brand_assets.sql) | platform_logo |
| [V84__notification_delivery_recovery.sql](../src/main/resources/db/migration/V84__notification_delivery_recovery.sql) | See view, constraint or data changes in SQL. |
| [V85__account_display_preferences.sql](../src/main/resources/db/migration/V85__account_display_preferences.sql) | See view, constraint or data changes in SQL. |
| [V86__invitation_hosts_time_and_palette.sql](../src/main/resources/db/migration/V86__invitation_hosts_time_and_palette.sql) | See view, constraint or data changes in SQL. |
| [V87__task_milestone_schedule.sql](../src/main/resources/db/migration/V87__task_milestone_schedule.sql) | task_assignment_history |
| [V88__report_time_range.sql](../src/main/resources/db/migration/V88__report_time_range.sql) | See view, constraint or data changes in SQL. |
| [V89__workspace_brand_profile.sql](../src/main/resources/db/migration/V89__workspace_brand_profile.sql) | workspace_brand_profile |
| [V90__reviewed_guest_reassignment.sql](../src/main/resources/db/migration/V90__reviewed_guest_reassignment.sql) | See view, constraint or data changes in SQL. |
| [V91__digital_line_corrections.sql](../src/main/resources/db/migration/V91__digital_line_corrections.sql) | payment_replacement, legacy_payment_match |
| [V92__confirmed_billing_refunds.sql](../src/main/resources/db/migration/V92__confirmed_billing_refunds.sql) | billing_refund |
| [V93__explicit_public_story_excerpt.sql](../src/main/resources/db/migration/V93__explicit_public_story_excerpt.sql) | See view, constraint or data changes in SQL. |
| [V95__cash_journal_and_financial_exceptions.sql](../src/main/resources/db/migration/V95__cash_journal_and_financial_exceptions.sql) | See view, constraint or data changes in SQL. |
| [V96__variance_and_staff_notices.sql](../src/main/resources/db/migration/V96__variance_and_staff_notices.sql) | See view, constraint or data changes in SQL. |
| [V97__staff_schedule_role_snapshot.sql](../src/main/resources/db/migration/V97__staff_schedule_role_snapshot.sql) | See view, constraint or data changes in SQL. |
| [V99__verified_bank_qr.sql](../src/main/resources/db/migration/V99__verified_bank_qr.sql) | bank_qr_asset, bank_qr_decision, bank_qr_publication |
| [V100__event_audit_reads.sql](../src/main/resources/db/migration/V100__event_audit_reads.sql) | event_audit_access |
| [V103__financial_decision_notices.sql](../src/main/resources/db/migration/V103__financial_decision_notices.sql) | See view, constraint or data changes in SQL. |
| [V104__unassigned_report_filters.sql](../src/main/resources/db/migration/V104__unassigned_report_filters.sql) | See view, constraint or data changes in SQL. |
| [V105__protected_event_owner_transfer.sql](../src/main/resources/db/migration/V105__protected_event_owner_transfer.sql) | event_owner_transfer |
| [V107__contract_expense_link.sql](../src/main/resources/db/migration/V107__contract_expense_link.sql) | See view, constraint or data changes in SQL. |
| [V108__closed_profile_redaction.sql](../src/main/resources/db/migration/V108__closed_profile_redaction.sql) | profile_redaction |
| [V109__event_code_and_private_cover.sql](../src/main/resources/db/migration/V109__event_code_and_private_cover.sql) | See view, constraint or data changes in SQL. |
| [V110__scoped_settings_history.sql](../src/main/resources/db/migration/V110__scoped_settings_history.sql) | display_setting_change |
| [V111__review_change_requests.sql](../src/main/resources/db/migration/V111__review_change_requests.sql) | review_change_request, review_change_submission |
| [V113__event_template_options.sql](../src/main/resources/db/migration/V113__event_template_options.sql) | event_required_field |
| [V114__approved_master_data_and_financial_policy.sql](../src/main/resources/db/migration/V114__approved_master_data_and_financial_policy.sql) | master_preset, master_preset_revision, event_financial_preset, event_policy_revision |
| [V117__ceremony_operating_timezone.sql](../src/main/resources/db/migration/V117__ceremony_operating_timezone.sql) | See view, constraint or data changes in SQL. |
| [V119__structured_audit.sql](../src/main/resources/db/migration/V119__structured_audit.sql) | See view, constraint or data changes in SQL. |
| [V120__private_image_retention.sql](../src/main/resources/db/migration/V120__private_image_retention.sql) | private_image_purge |
| [V123__paper_and_final_review_revisions.sql](../src/main/resources/db/migration/V123__paper_and_final_review_revisions.sql) | See view, constraint or data changes in SQL. |
| [V125__domain_review_policy.sql](../src/main/resources/db/migration/V125__domain_review_policy.sql) | event_decision_policy, event_decision_target, event_decision_vote, event_decision_return |
| [V126__verified_profile_phone.sql](../src/main/resources/db/migration/V126__verified_profile_phone.sql) | account_phone_change |
| [V127__workspace_audit_targets.sql](../src/main/resources/db/migration/V127__workspace_audit_targets.sql) | See view, constraint or data changes in SQL. |
| [V128__consented_notice_channels.sql](../src/main/resources/db/migration/V128__consented_notice_channels.sql) | notice_subscription, external_notice_delivery |
