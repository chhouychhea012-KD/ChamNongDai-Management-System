# Feature traceability

Results and execution commands appear in [release verification](RELEASE-VERIFICATION.md). The [60 acceptance scenarios](V2-ACCEPTANCE.md) and [module register](IMPLEMENTATION-STATUS.md) list the remaining checks.

The numbered requirement links open the exact source line in the supplied specification. TESTED marks the stated result where current tests exercise it. IMPLEMENTED identifies working source whose full acceptance is still to be confirmed. BLOCKED_EXTERNAL identifies provider-dependent requirements. IN_PROGRESS includes partial implementations and features with remaining acceptance evidence. The source and suite links at the beginning of each module identify where to inspect its coverage.

## M01 Public Website

[PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java), [PlatformService](../src/main/java/com/assignment/chamnongdai/service/PlatformService.java), [platform.py](../src/test/acceptance/platform.py).

Schema migrations [V20](../src/main/resources/db/migration/V20__platform_services.sql), [V23](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql).

Related acceptance scenarios AT-002, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M01-F01](PRODUCT-SPEC-v2.md#L227) | Landing page: hero, bilingual brand, product benefits, workflow steps, responsive CTA to registration; real product screenshots only when available. [Acceptance evidence](acceptance/M01-M12.md#L9) | TESTED |
| [M01-F02](PRODUCT-SPEC-v2.md#L228) | About, features and help: explain preparation, gifts, reconciliation, history; searchable FAQ and task-based help pages. [Acceptance evidence](acceptance/M01-M12.md#L10) | TESTED |
| [M01-F03](PRODUCT-SPEC-v2.md#L229) | Pricing page: published plans and limits only; hide purchase action until billing enabled. [Acceptance evidence](acceptance/M01-M12.md#L11) | TESTED |
| [M01-F04](PRODUCT-SPEC-v2.md#L230) | Contact form: name, email, subject, message, validation, spam/rate protection, support inbox and confirmation without leaking contact data. | TESTED |
| [M01-F05](PRODUCT-SPEC-v2.md#L231) | Privacy and terms: versioned, owner-reviewed policy content; record required acceptance at registration; no invented legal promises. [Acceptance evidence](acceptance/M01-M12.md#L12) | TESTED |
| [M01-F06](PRODUCT-SPEC-v2.md#L232) | Language switch: persist locale in session/account; translated navigation, forms, errors, help and metadata. [Acceptance evidence](acceptance/M01-M12.md#L13) | TESTED |
| [M01-F07](PRODUCT-SPEC-v2.md#L233) | SEO and accessibility: semantic headings, title/description, sitemap for public pages only, responsive menu, keyboard and screen-reader labels. [Acceptance evidence](acceptance/M01-M12.md#L14) | IMPLEMENTED |
| [M01-F08](PRODUCT-SPEC-v2.md#L234) | Publish content: platform admin manages draft/published content; sanitize rich text; no private data on public pages. [Acceptance evidence](acceptance/M01-M12.md#L15) | TESTED |

## M02 Authentication

[SecurityConfig](../src/main/java/com/assignment/chamnongdai/security/SecurityConfig.java), [IdentityService](../src/main/java/com/assignment/chamnongdai/service/IdentityService.java), [SecondFactorService](../src/main/java/com/assignment/chamnongdai/service/SecondFactorService.java), [PlatformWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/PlatformWorkflowTest.java), [SecondFactorTest](../src/test/java/com/assignment/chamnongdai/service/SecondFactorTest.java), [LoginSessions](../src/main/java/com/assignment/chamnongdai/security/LoginSessions.java), [LoginSessionsTest](../src/test/java/com/assignment/chamnongdai/security/LoginSessionsTest.java), [LoginSessionFilter](../src/main/java/com/assignment/chamnongdai/security/LoginSessionFilter.java), [RequestLimitsTest](../src/test/java/com/assignment/chamnongdai/service/RequestLimitsTest.java), [platform.py](../src/test/acceptance/platform.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V20](../src/main/resources/db/migration/V20__platform_services.sql), [V21](../src/main/resources/db/migration/V21__account_second_factor.sql).

Related acceptance scenarios AT-003, AT-004, AT-005. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M02-F01](PRODUCT-SPEC-v2.md#L250) | Register: validated unique normalized email, display name, optional phone, password and confirmation; always CLIENT; accept current terms. [Acceptance evidence](acceptance/M01-M12.md#L16) | TESTED |
| [M02-F02](PRODUCT-SPEC-v2.md#L251) | Email verification: single-use hashed token with expiry, resend throttle, safe generic responses; restrict unverified accounts according to policy. [Acceptance evidence](acceptance/M01-M12.md#L17) | TESTED |
| [M02-F03](PRODUCT-SPEC-v2.md#L252) | Form login: Spring Security authentication, BCrypt, account enabled/verified checks, session fixation protection, role-appropriate redirect and safe saved-request handling. | TESTED |
| [M02-F04](PRODUCT-SPEC-v2.md#L253) | Logout: POST with CSRF; invalidate session and authentication cookies; never use a mutating GET. | TESTED |
| [M02-F05](PRODUCT-SPEC-v2.md#L254) | Password recovery: non-enumerating request response, expiring hashed single-use reset token, revoke sessions after reset, invalidate used tokens. | TESTED |
| [M02-F06](PRODUCT-SPEC-v2.md#L255) | Password change: require current password and fresh authentication for sensitive changes; reject weak passwords and notify user. | TESTED |
| [M02-F07](PRODUCT-SPEC-v2.md#L256) | Login protection: rate limits by account and IP, progressive cooldown, safe error messages, account recovery and audit; avoid permanent attacker-triggered lockout. | TESTED |
| [M02-F08](PRODUCT-SPEC-v2.md#L257) | Session security: idle/absolute expiry, secure HttpOnly SameSite cookies, list/revoke sessions; enforce account and membership revocation. [Acceptance evidence](acceptance/M01-M12.md#L18) | IMPLEMENTED |
| [M02-F09](PRODUCT-SPEC-v2.md#L258) | MFA (P1): TOTP enrollment after reauthentication, encrypted secret, hashed one-use recovery codes, replay prevention; require for privileged accounts before production. | TESTED |
| [M02-F10](PRODUCT-SPEC-v2.md#L259) | Development mail: local test mailbox or explicit test adapter; never pretend verification delivery in production if SMTP absent. | TESTED |

## M03 User Profile

[IdentityService](../src/main/java/com/assignment/chamnongdai/service/IdentityService.java), [PublicController](../src/main/java/com/assignment/chamnongdai/controller/PublicController.java), [DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java), [platform.py](../src/test/acceptance/platform.py).

Schema migrations [V20](../src/main/resources/db/migration/V20__platform_services.sql), [V21](../src/main/resources/db/migration/V21__account_second_factor.sql), [V23](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql).

Related acceptance scenarios AT-004, AT-044. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M03-F01](PRODUCT-SPEC-v2.md#L275) | Profile view/edit: display name, optional Khmer/English names, phone and address; self-service only for own profile. [Acceptance evidence](acceptance/M01-M12.md#L19) | TESTED |
| [M03-F02](PRODUCT-SPEC-v2.md#L276) | Email/phone change: verify new address/number before switching; uniqueness and reauthentication; revoke sensitive sessions when needed. [Acceptance evidence](acceptance/M01-M12.md#L20) | IMPLEMENTED |
| [M03-F03](PRODUCT-SPEC-v2.md#L277) | Avatar: validate and resize image; private or explicitly public visibility; replace/remove and authorized serving. | TESTED |
| [M03-F04](PRODUCT-SPEC-v2.md#L278) | Preferences: locale, timezone, date/number format, notification channel and accessibility options. [Acceptance evidence](acceptance/M01-M12.md#L21) | TESTED |
| [M03-F05](PRODUCT-SPEC-v2.md#L279) | Security page: password change, MFA and session links via M02; show last login without exposing other accounts. [Acceptance evidence](acceptance/M01-M12.md#L22) | TESTED |
| [M03-F06](PRODUCT-SPEC-v2.md#L280) | Account closure: confirmation, ownership transfer and open-shift check; deactivate or anonymize eligible PII under approved retention policy; preserve financial references. | TESTED |

## M04 User Management

[AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java), [PlatformService](../src/main/java/com/assignment/chamnongdai/service/PlatformService.java), [platform.py](../src/test/acceptance/platform.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V20](../src/main/resources/db/migration/V20__platform_services.sql), [V23](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql), [V70](../src/main/resources/db/migration/V70__delegated_administration.sql), [V72](../src/main/resources/db/migration/V72__maintenance_windows.sql).

Related acceptance scenarios AT-005, AT-006. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M04-F01](PRODUCT-SPEC-v2.md#L296) | Directory: paginated name/email/role/status search, sorting, registration date and verified indicator; aggregate counts. [Acceptance evidence](acceptance/M01-M12.md#L23) | TESTED |
| [M04-F02](PRODUCT-SPEC-v2.md#L297) | Create account: authorized roles only; invitation/temporary setup token, not shared reusable default password; Super Admin creates Admin or Client. [Acceptance evidence](acceptance/M01-M12.md#L24) | TESTED |
| [M04-F03](PRODUCT-SPEC-v2.md#L298) | Details and edit: profile fields, eligible role changes via M05, account status and sanitized audit history. | TESTED |
| [M04-F04](PRODUCT-SPEC-v2.md#L299) | Lifecycle: PENDING, ACTIVE, SUSPENDED, DEACTIVATED; mandatory reason for suspension; session revocation; no hard delete of referenced user. [Acceptance evidence](acceptance/M01-M12.md#L25) | TESTED |
| [M04-F05](PRODUCT-SPEC-v2.md#L300) | Protect platform: Admin cannot promote or alter Super Admin/Admin accounts; Super Admin cannot disable self or last privileged account; preserve account history. | TESTED |
| [M04-F06](PRODUCT-SPEC-v2.md#L301) | Bulk actions: preview eligible client IDs; per-record authorization; reject mixed unauthorized scope; audited execution. | TESTED |
| [M04-F07](PRODUCT-SPEC-v2.md#L302) | Export: separate permission and sanitized CSV/XLSX, no hashes, secrets or private event financial information. | TESTED |

## M05 Roles & Permissions

[Access](../src/main/java/com/assignment/chamnongdai/security/Access.java), [EventRoleService](../src/main/java/com/assignment/chamnongdai/service/EventRoleService.java), [EventRoleController](../src/main/java/com/assignment/chamnongdai/controller/EventRoleController.java), [RoleDirectoryController](../src/main/java/com/assignment/chamnongdai/controller/RoleDirectoryController.java), [RouteSecurityTest](../src/test/java/com/assignment/chamnongdai/security/RouteSecurityTest.java), [route_permissions.py](../src/test/acceptance/route_permissions.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V6](../src/main/resources/db/migration/V6__delegated_event_reads.sql), [V70](../src/main/resources/db/migration/V70__delegated_administration.sql), [V76](../src/main/resources/db/migration/V76__protected_roles_and_grants.sql).

Related acceptance scenarios AT-005, AT-006, AT-007, AT-008, AT-059. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M05-F01](PRODUCT-SPEC-v2.md#L318) | Seed protected built-in platform/workspace/event roles and explicit permission catalog; default deny unknown keys. | TESTED |
| [M05-F02](PRODUCT-SPEC-v2.md#L319) | Permission resolver: evaluate enabled user, scoped membership, grants, record ownership, target lifecycle and delegation limits; shared service for every controller/service/export. [Acceptance evidence](acceptance/M01-M12.md#L26) | TESTED |
| [M05-F03](PRODUCT-SPEC-v2.md#L320) | Role CRUD (P1): create scoped custom roles, description, copy template, edit permissions, deactivate unused role; built-in role restrictions immutable. | TESTED |
| [M05-F04](PRODUCT-SPEC-v2.md#L321) | Permission matrix (P1): group by module, filter, grant/revoke, preview effective permissions; no wildcards or cross-scope escalation. | TESTED |
| [M05-F05](PRODUCT-SPEC-v2.md#L322) | Assign roles: event/workspace-specific membership; protected owner transfer; prevent assigning beyond actor authority. [Acceptance evidence](acceptance/M01-M12.md#L27) | TESTED |
| [M05-F06](PRODUCT-SPEC-v2.md#L323) | Navigation: server-rendered permission-aware menus and buttons; direct access still denied on server. [Acceptance evidence](acceptance/M01-M12.md#L28) | TESTED |
| [M05-F07](PRODUCT-SPEC-v2.md#L324) | Audit and revocation: record old/new grants and actor; invalidate permission cache/session as necessary; display assignment counts. [Acceptance evidence](acceptance/M01-M12.md#L29) | TESTED |

## M06 Workspace & Organization

[WorkspaceService](../src/main/java/com/assignment/chamnongdai/service/WorkspaceService.java), [WorkspaceController](../src/main/java/com/assignment/chamnongdai/controller/WorkspaceController.java), [LegacyUpgradeTest](../src/test/java/com/assignment/chamnongdai/service/LegacyUpgradeTest.java), [planning.py](../src/test/acceptance/planning.py), [WorkspaceProductTest](../src/test/java/com/assignment/chamnongdai/service/WorkspaceProductTest.java).

Schema migrations [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V7](../src/main/resources/db/migration/V7__workspace_transfer_and_schedule.sql), [V75](../src/main/resources/db/migration/V75__workspace_invitation_codes.sql).

Related acceptance scenarios AT-001, AT-006, AT-049. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M06-F01](PRODUCT-SPEC-v2.md#L340) | Create personal/family/business workspace: unique ID, name, type, owner, locale/currency defaults; personal workspace provisioned for new account. [Acceptance evidence](acceptance/M01-M12.md#L30) | TESTED |
| [M06-F02](PRODUCT-SPEC-v2.md#L341) | Migration: create one personal workspace per existing event owner; attach existing events and appropriate member scopes without broadening access; verify counts and IDs. | TESTED |
| [M06-F03](PRODUCT-SPEC-v2.md#L342) | Directory and switcher: list only authorized workspaces; clear stale event context when switching; direct requests revalidate membership. [Acceptance evidence](acceptance/M01-M12.md#L31) | TESTED |
| [M06-F04](PRODUCT-SPEC-v2.md#L343) | Profile: logo, contact, address and branding; optional business metadata; validated upload. [Acceptance evidence](acceptance/M01-M12.md#L32) | TESTED |
| [M06-F05](PRODUCT-SPEC-v2.md#L344) | Invite members: expiring token tied to intended email/workspace; accept/reject/resend/revoke; role assignment explicit, event financial access separate. | TESTED |
| [M06-F06](PRODUCT-SPEC-v2.md#L345) | Ownership transfer: recipient accepts, current owner reauthenticates; preserve at least one owner; audit change. | TESTED |
| [M06-F07](PRODUCT-SPEC-v2.md#L346) | Archive/deactivate workspace: no active events or unresolved financial operations; retain history, exports and policy-compliant access. [Acceptance evidence](acceptance/M01-M12.md#L33) | TESTED |
| [M06-F08](PRODUCT-SPEC-v2.md#L347) | Workspace analytics: aggregate only events user is authorized to view; multi-event filtering, no leakage by totals. [Acceptance evidence](acceptance/M01-M12.md#L34) | TESTED |

## M07 Client Dashboard

[DashboardController](../src/main/java/com/assignment/chamnongdai/controller/DashboardController.java), [DashboardService](../src/main/java/com/assignment/chamnongdai/service/DashboardService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V41](../src/main/resources/db/migration/V41__vendor_quotes_and_task_milestones.sql), [V52](../src/main/resources/db/migration/V52__task_planning.sql).

Related acceptance scenarios AT-007, AT-008, AT-042, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M07-F01](PRODUCT-SPEC-v2.md#L365) | My events and assigned events: real counts, status, upcoming date, event role, accessible event cards and list toggle. [Acceptance evidence](acceptance/M01-M12.md#L35) | TESTED |
| [M07-F02](PRODUCT-SPEC-v2.md#L366) | Quick actions: create event, prepare guests, record gift or review pending action only with permission and event state. [Acceptance evidence](acceptance/M01-M12.md#L36) | TESTED |
| [M07-F03](PRODUCT-SPEC-v2.md#L367) | Filters: workspace, event type/status, date range, search; stable pagination and sort; preserve query parameters. [Acceptance evidence](acceptance/M01-M12.md#L37) | TESTED |
| [M07-F04](PRODUCT-SPEC-v2.md#L368) | Calendar: day/week/month/year views; event dates and authorized tasks; correct Phnom Penh timezone. [Acceptance evidence](acceptance/M01-M12.md#L38) | TESTED |
| [M07-F05](PRODUCT-SPEC-v2.md#L369) | Recent activity: sanitized authorized actions, notifications, upcoming milestones, pending review counts. [Acceptance evidence](acceptance/M01-M12.md#L39) | TESTED |
| [M07-F06](PRODUCT-SPEC-v2.md#L370) | Financial overview: confirmed totals only for allowed events; original USD/KHR plus converted estimates with rate label; no public/global private amounts. [Acceptance evidence](acceptance/M01-M12.md#L40) | TESTED |
| [M07-F07](PRODUCT-SPEC-v2.md#L371) | Empty state/onboarding: first event walkthrough and help; no fake sample metrics in real account. [Acceptance evidence](acceptance/M01-M12.md#L41) | TESTED |

## M08 Wedding Event Management

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [WorkspaceService](../src/main/java/com/assignment/chamnongdai/service/WorkspaceService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V43](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql), [V44](../src/main/resources/db/migration/V44__readiness_history.sql), [V57](../src/main/resources/db/migration/V57__ceremony_defaults.sql).

Related acceptance scenarios AT-001, AT-009, AT-037, AT-038, AT-039. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M08-F01](PRODUCT-SPEC-v2.md#L387) | Event wizard: unique event code, name/type, couple names, start/end timestamps, venue/address, optional contact/cover, owner/workspace, expected guests, currency/rate. [Acceptance evidence](acceptance/M01-M12.md#L42) | TESTED |
| [M08-F02](PRODUCT-SPEC-v2.md#L388) | Event list and detail: scoped CRUD (archive rather than delete if referenced), search/filter/status and overview tabs. [Acceptance evidence](acceptance/M01-M12.md#L43) | TESTED |
| [M08-F03](PRODUCT-SPEC-v2.md#L389) | Edit profile: validate date order, required names/venue, event timezone and state; lock identity-affecting fields when financially posted or preserve snapshots. [Acceptance evidence](acceptance/M01-M12.md#L44) | TESTED |
| [M08-F04](PRODUCT-SPEC-v2.md#L390) | Lifecycle actions: DRAFT/PREPARING/READY/ACTIVE/RECONCILING/COMPLETED/ARCHIVED/CANCELLED per global gates; explicit action buttons and blocker messages. | TESTED |
| [M08-F05](PRODUCT-SPEC-v2.md#L391) | Event settings: accepted currencies, reporting currency, station defaults, locale, receipt format, permissions and readiness dependencies. [Acceptance evidence](acceptance/M01-M12.md#L45) | TESTED |
| [M08-F06](PRODUCT-SPEC-v2.md#L392) | Duplicate event: copy eligible settings/groups/templates only; new ID; do not copy guests without explicit selection, tokens, shifts, gifts or ledger. [Acceptance evidence](acceptance/M01-M12.md#L46) | TESTED |
| [M08-F07](PRODUCT-SPEC-v2.md#L393) | Cancel/archive: mandatory reason, no unresolved obligations; maintain status history and read-only access. [Acceptance evidence](acceptance/M01-M12.md#L47) | TESTED |

## M09 Ceremony Types

[CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [WorkspaceService](../src/main/java/com/assignment/chamnongdai/service/WorkspaceService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V45](../src/main/resources/db/migration/V45__receipt_access_and_ceremony_fields.sql), [V57](../src/main/resources/db/migration/V57__ceremony_defaults.sql).

Related acceptance scenarios AT-009, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M09-F01](PRODUCT-SPEC-v2.md#L409) | Seed wedding, engagement, housewarming, birthday, traditional ceremony and other; Khmer/English labels. | TESTED |
| [M09-F02](PRODUCT-SPEC-v2.md#L410) | Type CRUD: create/edit/disable code and names; immutable stable code after use; historical labels snapshot. [Acceptance evidence](acceptance/M01-M12.md#L48) | TESTED |
| [M09-F03](PRODUCT-SPEC-v2.md#L411) | Templates: required fields, terminology, default groups, relevant optional modules; wedding requires bride/groom, other type host/organizer instead. [Acceptance evidence](acceptance/M01-M12.md#L49) | TESTED |
| [M09-F04](PRODUCT-SPEC-v2.md#L412) | Custom fields: typed allowlisted definitions (text/date/number/choice), validation and order; no executable user expressions. [Acceptance evidence](acceptance/M01-M12.md#L50) | TESTED |
| [M09-F05](PRODUCT-SPEC-v2.md#L413) | Create event from type; only appropriate screens/labels shown; core gift/currency/ledger rules unchanged. [Acceptance evidence](acceptance/M01-M12.md#L51) | TESTED |
| [M09-F06](PRODUCT-SPEC-v2.md#L414) | Reports/filter: ceremony type and date across authorized events; disabled type remains readable in history. [Acceptance evidence](acceptance/M01-M12.md#L52) | TESTED |

## M10 Bride & Groom

[CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql).

Related acceptance scenarios AT-009, AT-013, AT-044. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M10-F01](PRODUCT-SPEC-v2.md#L430) | Bride/groom Khmer and English names; optional photo, parent names, short story; only consented public fields published. [Acceptance evidence](acceptance/M01-M12.md#L53) | TESTED |
| [M10-F02](PRODUCT-SPEC-v2.md#L431) | Couple profile edit with validation, image optimization and safe removal; no mandatory unnecessary sensitive fields. [Acceptance evidence](acceptance/M01-M12.md#L54) | TESTED |
| [M10-F03](PRODUCT-SPEC-v2.md#L432) | Family-side settings: BRIDE, GROOM, SHARED; stable classification codes, localized labels and group defaults. [Acceptance evidence](acceptance/M01-M12.md#L55) | TESTED |
| [M10-F04](PRODUCT-SPEC-v2.md#L433) | Summary cards: confirmed amounts and attendance by side; shared counted once; classification not legal ownership of money. [Acceptance evidence](acceptance/M01-M12.md#L56) | TESTED |
| [M10-F05](PRODUCT-SPEC-v2.md#L434) | Public preview: choose which photos/story fields appear in invitation; private details never auto-published. [Acceptance evidence](acceptance/M01-M12.md#L57) | TESTED |

## M11 Event Readiness

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [ReadinessWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/ReadinessWorkflowTest.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V43](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql), [V44](../src/main/resources/db/migration/V44__readiness_history.sql), [V53](../src/main/resources/db/migration/V53__readiness_follow_up.sql).

Related acceptance scenarios AT-009, AT-037. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M11-F01](PRODUCT-SPEC-v2.md#L450) | Checklist: event/profile/date/venue, accepted currency and rate, enabled recording staff, active station, independent reviewer, verification process, backup procedure, optional guest preparation. [Acceptance evidence](acceptance/M01-M12.md#L58) | TESTED |
| [M11-F02](PRODUCT-SPEC-v2.md#L451) | Automated checks: derive actual server state, mark critical versus advisory; manual check requires actor/time and optional evidence. [Acceptance evidence](acceptance/M01-M12.md#L59) | TESTED |
| [M11-F03](PRODUCT-SPEC-v2.md#L452) | Readiness score: completed applicable checks / applicable checks; exclude N/A; critical gates enforced regardless of score. [Acceptance evidence](acceptance/M01-M12.md#L60) | TESTED |
| [M11-F04](PRODUCT-SPEC-v2.md#L453) | Blockers: display missing items and authorized links to resolve; assign responsible user and due date. | TESTED |
| [M11-F05](PRODUCT-SPEC-v2.md#L454) | Submit READY and activate: transactionally re-evaluate checks, lock event; invalidate READY on critical configuration change. | TESTED |
| [M11-F06](PRODUCT-SPEC-v2.md#L455) | History: preserve check versions, activation actor and reason; grandfather already-active legacy events safely. | TESTED |

## M12 Event Team

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [planning.py](../src/test/acceptance/planning.py), [workflow.py](../src/test/acceptance/workflow.py), [WorkspaceProductTest](../src/test/java/com/assignment/chamnongdai/service/WorkspaceProductTest.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V7](../src/main/resources/db/migration/V7__workspace_transfer_and_schedule.sql), [V50](../src/main/resources/db/migration/V50__staff_invitations.sql), [V74](../src/main/resources/db/migration/V74__acknowledged_item_custody.sql), [V75](../src/main/resources/db/migration/V75__workspace_invitation_codes.sql).

Related acceptance scenarios AT-005, AT-007, AT-015, AT-058. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M12-F01](PRODUCT-SPEC-v2.md#L471) | Team list: display member, event role, active status, station and shift status; searchable/paginated. [Acceptance evidence](acceptance/M01-M12.md#L61) | TESTED |
| [M12-F02](PRODUCT-SPEC-v2.md#L472) | Assign existing user by verified email; invite new member with expiring intended-email token; prevent duplicate membership. [Acceptance evidence](acceptance/M01-M12.md#L62) | TESTED |
| [M12-F03](PRODUCT-SPEC-v2.md#L473) | Change event role/station: scoped permission and delegation validation; owner immutable except transfer. [Acceptance evidence](acceptance/M01-M12.md#L63) | TESTED |
| [M12-F04](PRODUCT-SPEC-v2.md#L474) | Schedule staff: start/end, station, role, optional notes; warn overlap and staffing gaps. [Acceptance evidence](acceptance/M01-M12.md#L64) | TESTED |
| [M12-F05](PRODUCT-SPEC-v2.md#L475) | Revoke access: block or safely transfer open shifts/pending custody; historical transactions retain actor; invalidate access promptly. | TESTED |
| [M12-F06](PRODUCT-SPEC-v2.md#L476) | Staff activity: authorized counts of assigned tasks, shift and recording actions; no ranking by gift value by default. [Acceptance evidence](acceptance/M01-M12.md#L65) | TESTED |

## M13 Guest Management

[GuestDirectoryService](../src/main/java/com/assignment/chamnongdai/service/GuestDirectoryService.java), [WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V31](../src/main/resources/db/migration/V31__guest_relationships.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql).

Related acceptance scenarios AT-010, AT-012. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M13-F01](PRODUCT-SPEC-v2.md#L494) | Guest directory: guest code, Khmer/English name, optional phone/address/company, relation, side, group, invitation count, actual count, invitation status, notes. [Acceptance evidence](acceptance/M13-M25.md#L7) | TESTED |
| [M13-F02](PRODUCT-SPEC-v2.md#L495) | Create/edit form: name required, normalized phone if present, nonnegative counts, valid group belonging to event, independent attendance and invitation fields. | TESTED |
| [M13-F03](PRODUCT-SPEC-v2.md#L496) | Search: name/code/phone (authorized), Khmer Unicode normalization, page/sort/filter by side/group/status; stable results. [Acceptance evidence](acceptance/M13-M25.md#L8) | TESTED |
| [M13-F04](PRODUCT-SPEC-v2.md#L497) | Duplicate warning: probable matches by name/phone/side, explicit override with reason; names never unique; optional controlled merge retaining aliases/references. | TESTED |
| [M13-F05](PRODUCT-SPEC-v2.md#L498) | Walk-in quick add: minimum name and side; optional household/attendee count; no required phone or payment; return to selected recording/check-in form. | TESTED |
| [M13-F06](PRODUCT-SPEC-v2.md#L499) | Guest detail: authorized profile, invitations, attendance timeline and gifts only if financial permission; cashier own gifts only. [Acceptance evidence](acceptance/M13-M25.md#L9) | TESTED |
| [M13-F07](PRODUCT-SPEC-v2.md#L500) | Bulk group/status update: preview, validate per row, atomic or explicit partial result; never mass-delete referenced guests. | TESTED |
| [M13-F08](PRODUCT-SPEC-v2.md#L501) | Archive/reactivate: retain contribution history and references; separate explicit financial corrections if wrong giver linked. [Acceptance evidence](acceptance/M13-M25.md#L10) | TESTED |

## M14 Guest Groups & Relationships

[GuestDirectoryService](../src/main/java/com/assignment/chamnongdai/service/GuestDirectoryService.java), [GuestOperationsTest](../src/test/java/com/assignment/chamnongdai/service/GuestOperationsTest.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V31](../src/main/resources/db/migration/V31__guest_relationships.sql), [V33](../src/main/resources/db/migration/V33__invitation_revisions_and_guest_import_groups.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql).

Related acceptance scenarios AT-010, AT-011, AT-012. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M14-F01](PRODUCT-SPEC-v2.md#L517) | Seed editable categories: family, relatives, friends, university, colleagues, partners, neighbors, VIP, parents' guests, other; localize labels. [Acceptance evidence](acceptance/M13-M25.md#L11) | TESTED |
| [M14-F02](PRODUCT-SPEC-v2.md#L518) | Group CRUD: unique normalized name per event, side optional, description, display order; archive rather than orphan references. [Acceptance evidence](acceptance/M13-M25.md#L12) | TESTED |
| [M14-F03](PRODUCT-SPEC-v2.md#L519) | Relationships: configurable catalog; assign one relationship and primary reporting group; optional secondary tags. | TESTED |
| [M14-F04](PRODUCT-SPEC-v2.md#L520) | Assignment: individual or bulk guest selection, move group, validate event scope; preserve historic report labels. [Acceptance evidence](acceptance/M13-M25.md#L13) | TESTED |
| [M14-F05](PRODUCT-SPEC-v2.md#L521) | Group summary: invited households/persons, actual attendees and authorized net gifts; avoid double counting if secondary tags used. [Acceptance evidence](acceptance/M13-M25.md#L14) | TESTED |

## M15 Guest Import & Export

[GuestTransferService](../src/main/java/com/assignment/chamnongdai/service/GuestTransferService.java), [GuestWorkbook](../src/main/java/com/assignment/chamnongdai/service/GuestWorkbook.java), [GuestWorkbookTest](../src/test/java/com/assignment/chamnongdai/service/GuestWorkbookTest.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V33](../src/main/resources/db/migration/V33__invitation_revisions_and_guest_import_groups.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql).

Related acceptance scenarios AT-011, AT-045. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M15-F01](PRODUCT-SPEC-v2.md#L537) | Download template: XLSX/CSV with column definitions, required name/side and optional phone/group/count; Khmer-compatible UTF-8. | TESTED |
| [M15-F02](PRODUCT-SPEC-v2.md#L538) | Upload XLSX/CSV or paste TSV: size/row limits, MIME/signature and archive bomb checks, ignore/reject executable formulas, safe parsing with streaming if needed. [Acceptance evidence](acceptance/M13-M25.md#L15) | TESTED |
| [M15-F03](PRODUCT-SPEC-v2.md#L539) | Column mapping and preview: normalize fields, identify duplicates within file/database, validate group/side/count; no writes until confirmation. | TESTED |
| [M15-F04](PRODUCT-SPEC-v2.md#L540) | Commit: actor/event-bound expiring import ID; explicit all-or-nothing default or accepted valid-only mode; idempotent; show created/skipped/error totals. | TESTED |
| [M15-F05](PRODUCT-SPEC-v2.md#L541) | Error report: row number, safe source values and reasons, downloadable; correct and reimport without duplicating successful rows. [Acceptance evidence](acceptance/M13-M25.md#L16) | TESTED |
| [M15-F06](PRODUCT-SPEC-v2.md#L542) | Import history: actor/time/count/status, retain only necessary files per retention policy. [Acceptance evidence](acceptance/M13-M25.md#L17) | TESTED |
| [M15-F07](PRODUCT-SPEC-v2.md#L543) | Export: honor filters and permitted columns; CSV injection protection; native XLSX cells typed as text where appropriate; audit sensitive downloads. | TESTED |

## M16 Digital Invitations

[InvitationService](../src/main/java/com/assignment/chamnongdai/service/InvitationService.java), [InvitationQr](../src/main/java/com/assignment/chamnongdai/service/InvitationQr.java), [GuestOperationsTest](../src/test/java/com/assignment/chamnongdai/service/GuestOperationsTest.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V32](../src/main/resources/db/migration/V32__invitation_checkin_tokens.sql), [V33](../src/main/resources/db/migration/V33__invitation_revisions_and_guest_import_groups.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql), [V60](../src/main/resources/db/migration/V60__invitation_gallery.sql), [V60.1](../src/main/resources/db/migration/V60_1__invitation_payment_instructions.sql).

Related acceptance scenarios AT-013, AT-044, AT-052. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M16-F01](PRODUCT-SPEC-v2.md#L559) | Template gallery: bilingual responsive wedding/ceremony layouts; safe editable colors/text/images; no arbitrary script or template execution. [Acceptance evidence](acceptance/M13-M25.md#L18) | TESTED |
| [M16-F02](PRODUCT-SPEC-v2.md#L560) | Editor and preview: couple/host name, schedule, venue, story, consented gallery, countdown, optional verified receiving-account instructions. [Acceptance evidence](acceptance/M13-M25.md#L19) | TESTED |
| [M16-F03](PRODUCT-SPEC-v2.md#L561) | Publish/version/unpublish: draft preview restricted; explicit public field selection; hide event private data and gift list. | TESTED |
| [M16-F04](PRODUCT-SPEC-v2.md#L562) | Personal invitation: high-entropy token, store hash, scoped guest/event/version, expiry/revocation; avoid guessable guest IDs and token logs. | TESTED |
| [M16-F05](PRODUCT-SPEC-v2.md#L563) | QR: encode invitation URL or separate single-purpose check-in token; do not encode gift amounts or sensitive data. | TESTED |
| [M16-F06](PRODUCT-SPEC-v2.md#L564) | Distribution: copy link, download printable card, opt-in sharing/email/Telegram integration when configured; track delivery status truthfully. [Acceptance evidence](acceptance/M13-M25.md#L20) | TESTED |
| [M16-F07](PRODUCT-SPEC-v2.md#L565) | Tracking: invited/sent/seen/responded metadata; privacy-conscious aggregated views; invitations editable/revocable. [Acceptance evidence](acceptance/M13-M25.md#L21) | TESTED |

## M17 RSVP

[InvitationService](../src/main/java/com/assignment/chamnongdai/service/InvitationService.java), [GuestOperationsTest](../src/test/java/com/assignment/chamnongdai/service/GuestOperationsTest.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V33](../src/main/resources/db/migration/V33__invitation_revisions_and_guest_import_groups.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql).

Related acceptance scenarios AT-012, AT-013. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M17-F01](PRODUCT-SPEC-v2.md#L581) | Guest accepts/declines, confirms attendee count within configured limit, optional minimal dietary/accessibility note; no gift required. | TESTED |
| [M17-F02](PRODUCT-SPEC-v2.md#L582) | Deadline and state: PENDING/ACCEPTED/DECLINED/CANCELLED; allow changes until deadline, authorized override audited. [Acceptance evidence](acceptance/M13-M25.md#L22) | TESTED |
| [M17-F03](PRODUCT-SPEC-v2.md#L583) | Single current response per invitation; preserve response history; use token and CSRF protection, idempotent submit. | TESTED |
| [M17-F04](PRODUCT-SPEC-v2.md#L584) | Staff dashboard: filter statuses, party counts, response rates and deadlines; distinguish invitations versus people. [Acceptance evidence](acceptance/M13-M25.md#L23) | TESTED |
| [M17-F05](PRODUCT-SPEC-v2.md#L585) | Manual response entry with actor/source; reminder preview and opt-in delivery status via notifications. [Acceptance evidence](acceptance/M13-M25.md#L24) | TESTED |
| [M17-F06](PRODUCT-SPEC-v2.md#L586) | Sync invited/expected count policy explicitly; RSVP never creates attendance or payment. | TESTED |

## M18 Attendance & Check-in

[GuestDirectoryService](../src/main/java/com/assignment/chamnongdai/service/GuestDirectoryService.java), [GuestOperationsTest](../src/test/java/com/assignment/chamnongdai/service/GuestOperationsTest.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V32](../src/main/resources/db/migration/V32__invitation_checkin_tokens.sql), [V34](../src/main/resources/db/migration/V34__guest_history_and_delivery.sql), [V60.2](../src/main/resources/db/migration/V60_2__attendance_request_keys.sql).

Related acceptance scenarios AT-010, AT-012, AT-013. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M18-F01](PRODUCT-SPEC-v2.md#L602) | Reception screen: quick search, name/side/group and invited/actual count; no financial fields; keyboard/mobile friendly. | TESTED |
| [M18-F02](PRODUCT-SPEC-v2.md#L603) | Manual check-in: set or increment actual count using explicit operation; capture actor/time; warn over-invitation rather than auto-reject legitimate attendees. [Acceptance evidence](acceptance/M13-M25.md#L25) | TESTED |
| [M18-F03](PRODUCT-SPEC-v2.md#L604) | Walk-in check-in: create minimal guest then record actual people atomically or clearly handle partial failure. | TESTED |
| [M18-F04](PRODUCT-SPEC-v2.md#L605) | QR scan (P1): verify event-scoped token, show guest identity, confirm count; no blind duplicate increments; manual fallback. | TESTED |
| [M18-F05](PRODUCT-SPEC-v2.md#L606) | Duplicate prevention: idempotency key, current check-in display, optimistic locking/version check; correction authorized with reason. [Acceptance evidence](acceptance/M13-M25.md#L26) | TESTED |
| [M18-F06](PRODUCT-SPEC-v2.md#L607) | Live attendance: invited people, actual people, guest records and attendance rate; zero denominator => N/A; walk-ins may yield >100%. [Acceptance evidence](acceptance/M13-M25.md#L27) | TESTED |
| [M18-F07](PRODUCT-SPEC-v2.md#L608) | Attendance log/export: date, staff, group and side filters; restrict sensitive notes. [Acceptance evidence](acceptance/M13-M25.md#L28) | TESTED |

## M19 Seating & Tables

[SeatingService](../src/main/java/com/assignment/chamnongdai/service/SeatingService.java), [GuestOperationsTest](../src/test/java/com/assignment/chamnongdai/service/GuestOperationsTest.java), [guest_portal.py](../src/test/acceptance/guest_portal.py).

Schema migrations [V30](../src/main/resources/db/migration/V30__guest_operations.sql), [V66](../src/main/resources/db/migration/V66__seating_table_side_and_vip.sql).

Related acceptance scenarios AT-014, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M19-F01](PRODUCT-SPEC-v2.md#L624) | Table CRUD: unique number/name, capacity, side/VIP/zone, coordinates optional; deactivate only after resolving assignments. | TESTED |
| [M19-F02](PRODUCT-SPEC-v2.md#L625) | Visual floor plan: responsive table cards/grid; accessible list alternative; drag/drop optional with server-confirmed save and keyboard move action. [Acceptance evidence](acceptance/M13-M25.md#L29) | TESTED |
| [M19-F03](PRODUCT-SPEC-v2.md#L626) | Assign guest/household or party subset, seat count, table capacity; transactional capacity lock to prevent overselling seats. | TESTED |
| [M19-F04](PRODUCT-SPEC-v2.md#L627) | Move/unassign: confirm target capacity, update atomically; handle guest count changes with warning/review. [Acceptance evidence](acceptance/M13-M25.md#L30) | TESTED |
| [M19-F05](PRODUCT-SPEC-v2.md#L628) | Reception lookup: guest/table number, occupancy, unassigned list; no gift values. [Acceptance evidence](acceptance/M13-M25.md#L31) | TESTED |
| [M19-F06](PRODUCT-SPEC-v2.md#L629) | Print/export: table plan, guest/table directory, remaining seats, count by group. [Acceptance evidence](acceptance/M13-M25.md#L32) | TESTED |

## M20 Gift Recording

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [GiftInput](../src/main/java/com/assignment/chamnongdai/service/GiftInput.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py), [GiftCaptureController](../src/main/java/com/assignment/chamnongdai/controller/GiftCaptureController.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V16](../src/main/resources/db/migration/V16__posting_sources_and_adjustment_keys.sql), [V55](../src/main/resources/db/migration/V55__emergency_paper_intake.sql).

Related acceptance scenarios AT-012, AT-016, AT-017, AT-018, AT-019, AT-022, AT-023, AT-025, AT-056. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M20-F01](PRODUCT-SPEC-v2.md#L647) | Fast cashier form: selected guest or walk-in, Khmer giver name, side, optional note; preserve guest/side snapshot and event code/receipt number. [Acceptance evidence](acceptance/M13-M25.md#L33) | TESTED |
| [M20-F02](PRODUCT-SPEC-v2.md#L648) | Monetary lines: cash USD/KHR, bank/QR USD/KHR; allow repeated legitimate gifts, multiple lines and methods; positive validated amount for entered line. | TESTED |
| [M20-F03](PRODUCT-SPEC-v2.md#L649) | Nonmonetary gift: item description/category/count, no invented cash equivalent; require at least one valid item or payment. [Acceptance evidence](acceptance/M13-M25.md#L34) | TESTED |
| [M20-F04](PRODUCT-SPEC-v2.md#L650) | Digital reference: receiving account, provider reference, optional private evidence; duplicate check and pending verification; multiple partial lines supported. | TESTED |
| [M20-F05](PRODUCT-SPEC-v2.md#L651) | Cash confirmation: actual received amounts, active authorized station/shift, server-side FX snapshot; no cash confirmation without shift. | TESTED |
| [M20-F06](PRODUCT-SPEC-v2.md#L652) | Summary preview: original totals, confirmed cash versus pending digital, converted estimate; server recomputes all amounts, never trust hidden totals. | TESTED |
| [M20-F07](PRODUCT-SPEC-v2.md#L653) | Transactional save: validate permission/state, idempotency payload hash, payment uniqueness, post ledger/cash/audit atomically; safe retry after network failure. | TESTED |
| [M20-F08](PRODUCT-SPEC-v2.md#L654) | Save and next: large controls, focus guest field, print optional acknowledgment, show clear success only after commit; keep form errors/values. [Acceptance evidence](acceptance/M13-M25.md#L35) | TESTED |
| [M20-F09](PRODUCT-SPEC-v2.md#L655) | Own history: cashier only own authorized records; corrections/refunds via M34, no destructive edit/delete of confirmed record. [Acceptance evidence](acceptance/M13-M25.md#L36) | TESTED |

## M21 Digital Gift Book

[GiftBookService](../src/main/java/com/assignment/chamnongdai/service/GiftBookService.java), [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V15](../src/main/resources/db/migration/V15__gift_status_projection.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V64](../src/main/resources/db/migration/V64__inventory_units_and_valuations.sql).

Related acceptance scenarios AT-007, AT-017, AT-042, AT-043. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M21-F01](PRODUCT-SPEC-v2.md#L671) | Directory: code, giver, side/group snapshot, date, confirmed USD/KHR, pending amount/count, method, effective status, cashier/station. | TESTED |
| [M21-F02](PRODUCT-SPEC-v2.md#L672) | Search/filter/sort/pagination: name/code/date/side/group/station/cashier/currency/method/status; allowlisted sort columns; stable pagination. | TESTED |
| [M21-F03](PRODUCT-SPEC-v2.md#L673) | Detail: original payment amounts, rate snapshot, verification and ledger entries, item list, correction/refund/receipt history, actor and timestamp. | TESTED |
| [M21-F04](PRODUCT-SPEC-v2.md#L674) | Summary: aggregate entire filtered result (not page only); confirmed net originals, pending/rejected separately, converted estimate using snapshots. | TESTED |
| [M21-F05](PRODUCT-SPEC-v2.md#L675) | Print and export: traditional gift book layout, Khmer-compatible fonts, authorized fields; same filters and totals as screen. [Acceptance evidence](acceptance/M13-M25.md#L37) | TESTED |
| [M21-F06](PRODUCT-SPEC-v2.md#L676) | Record actions: eligible correction/refund requests; no direct destructive changes; archive remains readable. [Acceptance evidence](acceptance/M13-M25.md#L38) | TESTED |

## M22 Non-monetary Gifts

[ItemInventoryService](../src/main/java/com/assignment/chamnongdai/service/ItemInventoryService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [ItemCustodyTest](../src/test/java/com/assignment/chamnongdai/service/ItemCustodyTest.java), [item_custody.py](../src/test/acceptance/item_custody.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V40](../src/main/resources/db/migration/V40__family_links_and_item_inventory.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql), [V45](../src/main/resources/db/migration/V45__receipt_access_and_ceremony_fields.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V64](../src/main/resources/db/migration/V64__inventory_units_and_valuations.sql), [V74](../src/main/resources/db/migration/V74__acknowledged_item_custody.sql).

Related acceptance scenarios AT-025, AT-041, AT-044. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M22-F01](PRODUCT-SPEC-v2.md#L692) | Record item with category, description, quantity, unit, giver/event and received timestamp; optional private photo. [Acceptance evidence](acceptance/M13-M25.md#L39) | TESTED |
| [M22-F02](PRODUCT-SPEC-v2.md#L693) | Category CRUD: gold/jewelry/household/other, localized labels and unit rules; disable unused category safely. | TESTED |
| [M22-F03](PRODUCT-SPEC-v2.md#L694) | Optional valuation (P1): amount/currency/date/source, clearly estimate only; not ledger income or cash balance. | TESTED |
| [M22-F04](PRODUCT-SPEC-v2.md#L695) | Inventory list: item status RECEIVED/TRANSFERRED/RETURNED, custodian/location, filter/group summaries. | TESTED |
| [M22-F05](PRODUCT-SPEC-v2.md#L696) | Handover/return (P1): receiver acknowledgment, quantity validation, reason, audit and versioned custody history; no monetary posting. | TESTED |
| [M22-F06](PRODUCT-SPEC-v2.md#L697) | Correction: preserve original item entry; authorized adjustment of quantity/description with history; prevent negative inventory. [Acceptance evidence](acceptance/M13-M25.md#L40) | TESTED |

## M23 Gift Receipts

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [GiftBookService](../src/main/java/com/assignment/chamnongdai/service/GiftBookService.java), [browser.py](../src/test/acceptance/browser.py).

Schema migrations [V11](../src/main/resources/db/migration/V11__receipt_versions.sql), [V45](../src/main/resources/db/migration/V45__receipt_access_and_ceremony_fields.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V62](../src/main/resources/db/migration/V62__cash_count_denominations.sql).

Related acceptance scenarios AT-013, AT-041, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M23-F01](PRODUCT-SPEC-v2.md#L713) | Generate unique event-scoped receipt number on confirmed contribution; snapshot giver, original confirmed amounts, item details, date/station/cashier. [Acceptance evidence](acceptance/M13-M25.md#L41) | TESTED |
| [M23-F02](PRODUCT-SPEC-v2.md#L714) | Pending acknowledgment: clearly separate unverified amounts and exclude from confirmed receipt; issue updated version after confirmation. [Acceptance evidence](acceptance/M13-M25.md#L42) | TESTED |
| [M23-F03](PRODUCT-SPEC-v2.md#L715) | Bilingual template: brand/couple/event, gratitude message, USD/KHR, optional rate label; print A4/A5/thermal widths. [Acceptance evidence](acceptance/M13-M25.md#L43) | TESTED |
| [M23-F04](PRODUCT-SPEC-v2.md#L716) | Reprint/download: same receipt version, no new gift/ledger entry; private PDF with Khmer-capable font embedding. | TESTED |
| [M23-F05](PRODUCT-SPEC-v2.md#L717) | Corrections/refunds: issue superseding receipt version referencing original; old copy visibly superseded but preserved. [Acceptance evidence](acceptance/M13-M25.md#L44) | TESTED |
| [M23-F06](PRODUCT-SPEC-v2.md#L718) | Optional guest share (P1): scoped expiring/revocable token, only own receipt, no other guest information; audit issue/revoke. [Acceptance evidence](acceptance/M13-M25.md#L45) | TESTED |

## M24 Historical Gift Management

[FamilyHistoryService](../src/main/java/com/assignment/chamnongdai/service/FamilyHistoryService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V40](../src/main/resources/db/migration/V40__family_links_and_item_inventory.sql), [V46](../src/main/resources/db/migration/V46__family_archives_and_reminders.sql), [V56](../src/main/resources/db/migration/V56__family_book_details.sql).

Related acceptance scenarios AT-006, AT-049. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M24-F01](PRODUCT-SPEC-v2.md#L734) | Private contact directory: Khmer/English name, phone optional, relationship, aliases and notes; workspace-scoped identity distinct from event guest. [Acceptance evidence](acceptance/M13-M25.md#L46) | TESTED |
| [M24-F02](PRODUCT-SPEC-v2.md#L735) | Link existing guests to contact manually or via reviewed suggestions; no automatic merge on name/phone alone. [Acceptance evidence](acceptance/M13-M25.md#L47) | TESTED |
| [M24-F03](PRODUCT-SPEC-v2.md#L736) | History timeline: completed incoming gifts and outgoing records, ceremony/date/original currency, source and permission check per event. [Acceptance evidence](acceptance/M13-M25.md#L48) | TESTED |
| [M24-F04](PRODUCT-SPEC-v2.md#L737) | Import old paper book: manual or CSV/XLSX, provenance, date, amounts/currency and source note; label historical/unverified; never add to active event ledger. [Acceptance evidence](acceptance/M13-M25.md#L49) | TESTED |
| [M24-F05](PRODUCT-SPEC-v2.md#L738) | Contact merge/split: authorized review, preserve aliases and links; detect conflicts; audit and reversible mapping. [Acceptance evidence](acceptance/M13-M25.md#L50) | TESTED |
| [M24-F06](PRODUCT-SPEC-v2.md#L739) | Search/report: date range, contact, event/ceremony and incoming/outgoing originals; optional historical conversion labeled separately. [Acceptance evidence](acceptance/M13-M25.md#L51) | TESTED |
| [M24-F07](PRODUCT-SPEC-v2.md#L740) | Privacy controls: contacts and private notes visible only to explicitly granted family workspace members; no cross-workspace search. [Acceptance evidence](acceptance/M13-M25.md#L52) | TESTED |

## M25 Outgoing Gifts

[FamilyHistoryService](../src/main/java/com/assignment/chamnongdai/service/FamilyHistoryService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V46](../src/main/resources/db/migration/V46__family_archives_and_reminders.sql), [V56](../src/main/resources/db/migration/V56__family_book_details.sql).

Related acceptance scenarios AT-006, AT-049. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M25-F01](PRODUCT-SPEC-v2.md#L756) | Record gifts voluntarily given to another person: contact, event type/name/date, original USD/KHR lines, method and notes. [Acceptance evidence](acceptance/M13-M25.md#L53) | TESTED |
| [M25-F02](PRODUCT-SPEC-v2.md#L757) | Upcoming ceremony reminder: user-configured date, opt-in notifications, no auto-payment or compulsory amount suggestion. [Acceptance evidence](acceptance/M13-M25.md#L54) | TESTED |
| [M25-F03](PRODUCT-SPEC-v2.md#L758) | History reference: display previous gifts received from contact with provenance and dates, not required repayment. [Acceptance evidence](acceptance/M13-M25.md#L55) | TESTED |
| [M25-F04](PRODUCT-SPEC-v2.md#L759) | Edit/correct/archive own record with reason, version history; prevent negative new amounts; historical entry distinct from incoming event ledger. [Acceptance evidence](acceptance/M13-M25.md#L56) | TESTED |
| [M25-F05](PRODUCT-SPEC-v2.md#L760) | Search/filter/export: by person, event type/year, currency and method; independent incoming/outgoing totals. [Acceptance evidence](acceptance/M13-M25.md#L57) | TESTED |
| [M25-F06](PRODUCT-SPEC-v2.md#L761) | Privacy: restrict family financial history; no public guest comparison or messaging about contribution amounts. [Acceptance evidence](acceptance/M13-M25.md#L58) | TESTED |

## M26 Payment Management

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [BankService](../src/main/java/com/assignment/chamnongdai/service/BankService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java).

Schema migrations [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V13](../src/main/resources/db/migration/V13__receiving_accounts_and_statement.sql), [V16](../src/main/resources/db/migration/V16__posting_sources_and_adjustment_keys.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql).

Related acceptance scenarios AT-019, AT-020, AT-021, AT-029. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M26-F01](PRODUCT-SPEC-v2.md#L779) | Payment directory: gift reference, method, currency, original amount, receiving account, reference, effective status, recorder/time; filters and pagination. | TESTED |
| [M26-F02](PRODUCT-SPEC-v2.md#L780) | Cash receipt: confirmed only after actual receipt in open shift; digital verification queue independent of cashier shift. [Acceptance evidence](acceptance/M26-M39.md#L5) | TESTED |
| [M26-F03](PRODUCT-SPEC-v2.md#L781) | Bank/QR verification: match receiving account, amount, currency, transaction reference and actual receipt; require verifier identity and reason; screenshots supplementary only. [Acceptance evidence](acceptance/M26-M39.md#L6) | TESTED |
| [M26-F04](PRODUCT-SPEC-v2.md#L782) | Reject invalid/duplicate transfer with reason; retain original record and evidence; correction creates new eligible line rather than overwriting confirmed history. [Acceptance evidence](acceptance/M26-M39.md#L7) | TESTED |
| [M26-F05](PRODUCT-SPEC-v2.md#L783) | Mixed/partial payments: derive gift status from individual confirmed/pending/rejected lines; payment method summary derived from ledger. [Acceptance evidence](acceptance/M26-M39.md#L8) | TESTED |
| [M26-F06](PRODUCT-SPEC-v2.md#L784) | Evidence upload: private authorized file, type/size checks and retention; redact unnecessary bank details; do not log attachment tokens. [Acceptance evidence](acceptance/M26-M39.md#L9) | TESTED |
| [M26-F07](PRODUCT-SPEC-v2.md#L785) | Verification concurrency: lock target, pending-only transition, one receipt posting, unique provider reference; idempotent repeat action. | TESTED |
| [M26-F08](PRODUCT-SPEC-v2.md#L786) | Refund link: use M34; preserve original payment and show net/refund history; reconciliation and report consistency. [Acceptance evidence](acceptance/M26-M39.md#L10) | TESTED |

## M27 Currencies & Exchange Rates

[Rules](../src/main/java/com/assignment/chamnongdai/service/Rules.java), [WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V43](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql), [V63](../src/main/resources/db/migration/V63__stations_and_effective_rates.sql).

Related acceptance scenarios AT-017, AT-018, AT-024. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M27-F01](PRODUCT-SPEC-v2.md#L802) | Master currencies: stable ISO codes USD/KHR, symbols, decimal scales, active status; no disabling currency with pending operations. [Acceptance evidence](acceptance/M26-M39.md#L11) | TESTED |
| [M27-F02](PRODUCT-SPEC-v2.md#L803) | Configure accepted currencies and base reporting currency per event; require valid accounting rate for conversion. | TESTED |
| [M27-F03](PRODUCT-SPEC-v2.md#L804) | Exchange rate CRUD: positive KHR per USD, effective date/time, source note and creator; append version rather than overwrite used rates. | TESTED |
| [M27-F04](PRODUCT-SPEC-v2.md#L805) | Conversion preview: original totals and labeled estimates both directions; server calculates with BigDecimal and consistent rounding policy. [Acceptance evidence](acceptance/M26-M39.md#L12) | TESTED |
| [M27-F05](PRODUCT-SPEC-v2.md#L806) | Snapshot: immutable applicable rate on each confirmed/draft payment according to documented recording policy; reversal uses original rate. | TESTED |
| [M27-F06](PRODUCT-SPEC-v2.md#L807) | History/report: effective rates, original and converted amounts, filter by event/date; optional what-if conversion clearly separate from accounting history. [Acceptance evidence](acceptance/M26-M39.md#L13) | TESTED |

## M28 Financial Ledger

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [GiftBookService](../src/main/java/com/assignment/chamnongdai/service/GiftBookService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [LegacyUpgradeTest](../src/test/java/com/assignment/chamnongdai/service/LegacyUpgradeTest.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V16](../src/main/resources/db/migration/V16__posting_sources_and_adjustment_keys.sql).

Related acceptance scenarios AT-017, AT-019, AT-023, AT-026, AT-046, AT-047. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M28-F01](PRODUCT-SPEC-v2.md#L823) | Posting service: append receipt/reversal/correction/refund signed entries with event/workspace, payment/gift reference, currency, original rate, source type/id, actor and timestamp. [Acceptance evidence](acceptance/M26-M39.md#L14) | TESTED |
| [M28-F02](PRODUCT-SPEC-v2.md#L824) | Unique source posting key; DB append-only enforcement and restricted runtime privileges; no public CRUD for posted entries. | TESTED |
| [M28-F03](PRODUCT-SPEC-v2.md#L825) | Read directory: filter by date, type, currency, station/cashier, source/gift; inspect linked document and adjustment history. | TESTED |
| [M28-F04](PRODUCT-SPEC-v2.md#L826) | Financial summary: confirmed net per currency, converted using entry rate snapshots; separate pending, noncash, custody and expense data. [Acceptance evidence](acceptance/M26-M39.md#L15) | TESTED |
| [M28-F05](PRODUCT-SPEC-v2.md#L827) | Consistency checks: compare payment net, adjustment execution, ledger source, cash movement and report totals; exception report without silently rewriting records. [Acceptance evidence](acceptance/M26-M39.md#L16) | TESTED |
| [M28-F06](PRODUCT-SPEC-v2.md#L828) | Final snapshots: reporting version, cutoff, source record references/hash, approver; immutable totals and documented rounding. [Acceptance evidence](acceptance/M26-M39.md#L17) | TESTED |
| [M28-F07](PRODUCT-SPEC-v2.md#L829) | Recovery: authorized compensating transactions with reason and independent approval; never direct UPDATE/DELETE confirmed ledger. | TESTED |

## M29 Bank Account & KHQR

[BankService](../src/main/java/com/assignment/chamnongdai/service/BankService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java).

Schema migrations [V13](../src/main/resources/db/migration/V13__receiving_accounts_and_statement.sql), [V60.1](../src/main/resources/db/migration/V60_1__invitation_payment_instructions.sql), [V64](../src/main/resources/db/migration/V64__inventory_units_and_valuations.sql).

Related acceptance scenarios AT-020, AT-021, AT-052, AT-053. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M29-F01](PRODUCT-SPEC-v2.md#L845) | Receiving accounts: authorized owner, bank name, masked account identifier, currency, verification status, active flag; private full details encrypted where necessary. [Acceptance evidence](acceptance/M26-M39.md#L18) | TESTED |
| [M29-F02](PRODUCT-SPEC-v2.md#L846) | Static QR upload/display: validate image and intended receiving account, owner confirms destination and explicit publication; never claim a payment is made by scanning. [Acceptance evidence](acceptance/M26-M39.md#L19) | TESTED |
| [M29-F03](PRODUCT-SPEC-v2.md#L847) | Manual verification/reconciliation: import or enter bank statement references, match amount/currency/account, detect duplicates and unmatched rows; only verified actual receipt posts. [Acceptance evidence](acceptance/M26-M39.md#L20) | TESTED |
| [M29-F04](PRODUCT-SPEC-v2.md#L848) | Bank report: recorded pending/confirmed, bank matched/unmatched, discrepancy and reviewer; authorized exports with masked identifiers. | TESTED |
| [M29-F05](PRODUCT-SPEC-v2.md#L849) | Provider adapter (P3): configure real approved bank/KHQR integration from provider documentation, secrets via environment/secret store; feature flag disabled by default. | BLOCKED_EXTERNAL |
| [M29-F06](PRODUCT-SPEC-v2.md#L850) | Dynamic QR and status (P3): create provider-authorized request if supported; bind event/payment, verify actual amount/currency/account, expiration and status; no platform custody. | BLOCKED_EXTERNAL |
| [M29-F07](PRODUCT-SPEC-v2.md#L851) | Authenticated callback/polling (P3): verify provider signature/authentication, prevent replay, unique event ID, durable retries and reconciliation; no trust of browser redirect or QR screenshot. | BLOCKED_EXTERNAL |
| [M29-F08](PRODUCT-SPEC-v2.md#L852) | Integration health and fallback: surface configuration/connection errors, retain manual verification; do not invent endpoints, credentials or pretend real confirmation. [Acceptance evidence](acceptance/M26-M39.md#L21) | IN_PROGRESS |

## M30 Recording Stations

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V7](../src/main/resources/db/migration/V7__workspace_transfer_and_schedule.sql), [V43](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql), [V63](../src/main/resources/db/migration/V63__stations_and_effective_rates.sql).

Related acceptance scenarios AT-015, AT-016, AT-057. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M30-F01](PRODUCT-SPEC-v2.md#L868) | Create station: unique event code/name, location label, bride/groom/shared classification optional, enabled flag. [Acceptance evidence](acceptance/M26-M39.md#L22) | TESTED |
| [M30-F02](PRODUCT-SPEC-v2.md#L869) | Directory/detail: assigned users, current shift state, authorized station totals and status. [Acceptance evidence](acceptance/M26-M39.md#L23) | TESTED |
| [M30-F03](PRODUCT-SPEC-v2.md#L870) | Edit/disable: cannot deactivate station with active/review shift or unresolved transfer; preserve historic name/code snapshot. | TESTED |
| [M30-F04](PRODUCT-SPEC-v2.md#L871) | Assign cashier: eligible event member and schedule; explicit shift ownership; no shared credential. [Acceptance evidence](acceptance/M26-M39.md#L24) | TESTED |
| [M30-F05](PRODUCT-SPEC-v2.md#L872) | Station restrictions: one active/review shift per station; validate event and staff assignment when opening; configurable permitted methods if needed. | TESTED |
| [M30-F06](PRODUCT-SPEC-v2.md#L873) | Station summary: confirmed gift amounts by station, expected cash by active shift, pending counts; avoid duplicating transfers. [Acceptance evidence](acceptance/M26-M39.md#L25) | TESTED |

## M31 Cashier Shifts

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py), [ShiftReceiptController](../src/main/java/com/assignment/chamnongdai/controller/ShiftReceiptController.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V2](../src/main/resources/db/migration/V2__cashier_shift_balance.sql), [V14](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql), [V62](../src/main/resources/db/migration/V62__cash_count_denominations.sql), [V65](../src/main/resources/db/migration/V65__shift_custody.sql), [V81](../src/main/resources/db/migration/V81__shift_receipt_history.sql).

Related acceptance scenarios AT-015, AT-016, AT-033, AT-034, AT-035, AT-036, AT-058. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M31-F01](PRODUCT-SPEC-v2.md#L889) | Open shift: choose authorized active station, enter USD/KHR opening balances and source/custodian; enforce one active/review shift per station/cashier. | TESTED |
| [M31-F02](PRODUCT-SPEC-v2.md#L890) | Shift dashboard: opened time, cashier, station, original gift receipts, expected cash, handovers, pending adjustments and counts; own-only cashier scope. | TESTED |
| [M31-F03](PRODUCT-SPEC-v2.md#L891) | Cash operation validation: event ACTIVE for receipts, open shift, sufficient available amount for physical outflow; lock shift and event. | TESTED |
| [M31-F04](PRODUCT-SPEC-v2.md#L892) | Submit cash count: amounts/denominations, timestamp, explanation for variance; freeze new cash recording while reviewing. | TESTED |
| [M31-F05](PRODUCT-SPEC-v2.md#L893) | Close shift: zero variance auto-close only if no pending operations; discrepancy independent review; preserve closure record/custody destination. | TESTED |
| [M31-F06](PRODUCT-SPEC-v2.md#L894) | Shift history: open/review/closed, counts and revisions, actor, custody, filters and printable report. [Acceptance evidence](acceptance/M26-M39.md#L26) | TESTED |
| [M31-F07](PRODUCT-SPEC-v2.md#L895) | Abandoned shift recovery: authorized manager transfer/reassignment or controlled close with evidence and independent approval; never silently delete shift. | TESTED |

## M32 Cash Handover

[CustodyService](../src/main/java/com/assignment/chamnongdai/service/CustodyService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V12](../src/main/resources/db/migration/V12__internal_cash_custody.sql).

Related acceptance scenarios AT-031, AT-032, AT-035. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M32-F01](PRODUCT-SPEC-v2.md#L911) | Request transfer: source shift/custody, destination authorized internal or external custodian, currency, positive amount, reason and request key. [Acceptance evidence](acceptance/M26-M39.md#L27) | TESTED |
| [M32-F02](PRODUCT-SPEC-v2.md#L912) | Available balance: reserve pending amount, reject overcommit/insufficient cash, lock source and destination consistently. | TESTED |
| [M32-F03](PRODUCT-SPEC-v2.md#L913) | Receiver acknowledgment: named actor confirms actual physical receipt and currency; external receiver identity documented and independently reviewed. [Acceptance evidence](acceptance/M26-M39.md#L28) | TESTED |
| [M32-F04](PRODUCT-SPEC-v2.md#L914) | Approval/rejection: independent reviewer, sender cannot approve own transfer; canceled/rejected releases reservation and posts nothing. | TESTED |
| [M32-F05](PRODUCT-SPEC-v2.md#L915) | Posting: atomically linked debit/credit for internal transfer, external departure and acknowledgment; no gift income change; immutable movement references. | TESTED |
| [M32-F06](PRODUCT-SPEC-v2.md#L916) | Transfer list/detail: pending/confirmed/rejected/cancelled, source/destination, reference, times, receipt and audit. [Acceptance evidence](acceptance/M26-M39.md#L29) | TESTED |
| [M32-F07](PRODUCT-SPEC-v2.md#L917) | Central custody summary: balance per currency/custodian, retained cash from closed shifts, movement reconciliation; prevent double count opening transfers. [Acceptance evidence](acceptance/M26-M39.md#L30) | TESTED |

## M33 Cash Reconciliation

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [CustodyService](../src/main/java/com/assignment/chamnongdai/service/CustodyService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V2](../src/main/resources/db/migration/V2__cashier_shift_balance.sql), [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V14](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql), [V62](../src/main/resources/db/migration/V62__cash_count_denominations.sql), [V65](../src/main/resources/db/migration/V65__shift_custody.sql), [V79](../src/main/resources/db/migration/V79__private_variance_evidence.sql).

Related acceptance scenarios AT-033, AT-034, AT-035, AT-036. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M33-F01](PRODUCT-SPEC-v2.md#L933) | Expected cash calculation per original currency from opening and signed cash movements; pending transactions shown separately, no bank amount included. | TESTED |
| [M33-F02](PRODUCT-SPEC-v2.md#L934) | Physical count: enter total or banknote denominations (USD/KHR), validate nonnegative values and arithmetic; retain entered count snapshot. | TESTED |
| [M33-F03](PRODUCT-SPEC-v2.md#L935) | Variance: actual minus expected, shortage/overage classification, reason and optional evidence; exact by currency, not converted netting. | TESTED |
| [M33-F04](PRODUCT-SPEC-v2.md#L936) | Submit and freeze: lock shift, prevent pending cash operations, snapshot expected/actual/cutoff, mark REVIEW if discrepancy. | TESTED |
| [M33-F05](PRODUCT-SPEC-v2.md#L937) | Review: independent approval or reject/request recount; preserve previous version; no fake gift adjustment to force balance. | TESTED |
| [M33-F06](PRODUCT-SPEC-v2.md#L938) | Close and central reconciliation: confirm closing custody and cash handovers, reconcile event-level physical cash across accounts. [Acceptance evidence](acceptance/M26-M39.md#L31) | TESTED |
| [M33-F07](PRODUCT-SPEC-v2.md#L939) | Reports: shift, station, custody and event totals, variance explanation and approval version, printable/audited export. [Acceptance evidence](acceptance/M26-M39.md#L32) | TESTED |

## M34 Corrections & Refunds

[FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py), [AdjustmentVersionTest](../src/test/java/com/assignment/chamnongdai/service/AdjustmentVersionTest.java).

Schema migrations [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V14](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql), [V16](../src/main/resources/db/migration/V16__posting_sources_and_adjustment_keys.sql), [V17](../src/main/resources/db/migration/V17__refund_execution_review.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V77](../src/main/resources/db/migration/V77__adjustment_target_versions.sql).

Related acceptance scenarios AT-027, AT-028, AT-029, AT-030, AT-040. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M34-F01](PRODUCT-SPEC-v2.md#L955) | Correction request: original payment/gift, kind RECORDING_CORRECTION/VOID/REFUND/METADATA, proposed change, magnitude, reason, evidence and target version. | TESTED |
| [M34-F02](PRODUCT-SPEC-v2.md#L956) | Validate balance: receipt correction uses signed delta or linked reversal/replacement; refund reserves remaining amount and never over-refunds; no negative net confirmed payment. | TESTED |
| [M34-F03](PRODUCT-SPEC-v2.md#L957) | Metadata correction: giver/side/group changes preserve original snapshot and require appropriate review; use versioned reporting projection, no ledger amount mutation. | TESTED |
| [M34-F04](PRODUCT-SPEC-v2.md#L958) | Independent approval: reviewer cannot be requester, verify target hasn't changed; approve/reject/revise/cancel with mandatory decision reason. | TESTED |
| [M34-F05](PRODUCT-SPEC-v2.md#L959) | Recording correction posts delta and adjusts expected cash for original open shift, not an actual cash return; post-close changes require M43 amendment. | TESTED |
| [M34-F06](PRODUCT-SPEC-v2.md#L960) | Refund execution: approval authorizes payment; custodian confirms actual returned cash from open authorized shift or finance verifies real digital refund reference; idempotent posting once. | TESTED |
| [M34-F07](PRODUCT-SPEC-v2.md#L961) | History: original and proposed values, request/version, approval, execution and linked postings; effective gift status and superseding receipt. [Acceptance evidence](acceptance/M26-M39.md#L33) | TESTED |
| [M34-F08](PRODUCT-SPEC-v2.md#L962) | Failure/cancellation: release reservation only if money not returned; preserve evidence and flag ambiguous external execution for reconciliation. | TESTED |

## M35 Budget

[PlanningService](../src/main/java/com/assignment/chamnongdai/service/PlanningService.java), [planning.py](../src/test/acceptance/planning.py), [PlanningReviewsTest](../src/test/java/com/assignment/chamnongdai/service/PlanningReviewsTest.java).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V47](../src/main/resources/db/migration/V47__expense_returns.sql), [V54](../src/main/resources/db/migration/V54__vendor_and_budget_controls.sql), [V58](../src/main/resources/db/migration/V58__budget_periods_and_expense_custody.sql), [V78](../src/main/resources/db/migration/V78__planning_review_policies.sql).

Related acceptance scenarios AT-050. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M35-F01](PRODUCT-SPEC-v2.md#L980) | Create budget with base reporting currency and original USD/KHR allocations; categories venue, catering, decoration, clothes, makeup, media, music, invitations, transport, other. [Acceptance evidence](acceptance/M26-M39.md#L34) | TESTED |
| [M35-F02](PRODUCT-SPEC-v2.md#L981) | Allocate planned amounts by category, notes and effective period; positive values, totals automatically calculated. [Acceptance evidence](acceptance/M26-M39.md#L35) | TESTED |
| [M35-F03](PRODUCT-SPEC-v2.md#L982) | Submit/approve version; revised budget has reason and independent review; preserve prior approved versions. | TESTED |
| [M35-F04](PRODUCT-SPEC-v2.md#L983) | Track commitments, approved expenses and actual paid separately; remaining allocation and utilization; zero budget displays N/A for percentage. [Acceptance evidence](acceptance/M26-M39.md#L36) | TESTED |
| [M35-F05](PRODUCT-SPEC-v2.md#L984) | Warnings for over-budget categories; configurable block or require exception approval, not silent negative balances. [Acceptance evidence](acceptance/M26-M39.md#L37) | TESTED |
| [M35-F06](PRODUCT-SPEC-v2.md#L985) | Dashboard/export: planned vs committed vs paid and gift income comparison separately; use documented conversion rates. [Acceptance evidence](acceptance/M26-M39.md#L38) | TESTED |

## M36 Expenses

[PlanningService](../src/main/java/com/assignment/chamnongdai/service/PlanningService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [planning.py](../src/test/acceptance/planning.py), [PlanningReviewsTest](../src/test/java/com/assignment/chamnongdai/service/PlanningReviewsTest.java).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql), [V47](../src/main/resources/db/migration/V47__expense_returns.sql), [V54](../src/main/resources/db/migration/V54__vendor_and_budget_controls.sql), [V58](../src/main/resources/db/migration/V58__budget_periods_and_expense_custody.sql), [V78](../src/main/resources/db/migration/V78__planning_review_policies.sql).

Related acceptance scenarios AT-050. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M36-F01](PRODUCT-SPEC-v2.md#L1001) | Expense form: category, supplier, description, invoice/reference, original currency/amount, date, due date and private attachments. [Acceptance evidence](acceptance/M26-M39.md#L39) | TESTED |
| [M36-F02](PRODUCT-SPEC-v2.md#L1002) | Lifecycle: DRAFT, PENDING_APPROVAL, APPROVED, REJECTED, PARTIALLY_PAID, PAID, CANCELLED; paid status derived from confirmed payment records. [Acceptance evidence](acceptance/M26-M39.md#L40) | TESTED |
| [M36-F03](PRODUCT-SPEC-v2.md#L1003) | Approval: compare budget and commitments, independent review, exception reasons; approved expense not automatically paid. | TESTED |
| [M36-F04](PRODUCT-SPEC-v2.md#L1004) | Record actual payments: partial/full, method, currency and verified reference; prevent overpayment; linked custody outflow only if explicitly paid from event cash with permission. | TESTED |
| [M36-F05](PRODUCT-SPEC-v2.md#L1005) | Corrections/refunds: append expense ledger adjustment, retain invoice and actual payment history; no changes to gift ledger. [Acceptance evidence](acceptance/M26-M39.md#L41) | TESTED |
| [M36-F06](PRODUCT-SPEC-v2.md#L1006) | Search/filter/export: supplier, date/category, status, paid/unpaid balances, original currency and converted totals. [Acceptance evidence](acceptance/M26-M39.md#L42) | TESTED |
| [M36-F07](PRODUCT-SPEC-v2.md#L1007) | Financial summary: net gifts less actual paid expenses labeled as such, not total family wealth; distinguish obligations and actual outflows. [Acceptance evidence](acceptance/M26-M39.md#L43) | TESTED |

## M37 Vendors & Suppliers

[PlanningService](../src/main/java/com/assignment/chamnongdai/service/PlanningService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V41](../src/main/resources/db/migration/V41__vendor_quotes_and_task_milestones.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql), [V54](../src/main/resources/db/migration/V54__vendor_and_budget_controls.sql).

Related acceptance scenarios AT-044, AT-050. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M37-F01](PRODUCT-SPEC-v2.md#L1023) | Vendor directory: service category, business name, contact details, address, optional notes; workspace reuse with explicit event association. [Acceptance evidence](acceptance/M26-M39.md#L44) | TESTED |
| [M37-F02](PRODUCT-SPEC-v2.md#L1024) | Service categories: catering, venue, decoration, photography/video, clothing, makeup, music, transport; configurable. [Acceptance evidence](acceptance/M26-M39.md#L45) | TESTED |
| [M37-F03](PRODUCT-SPEC-v2.md#L1025) | Quotation comparison: price/currency, scope, dates, validity, terms and attachments; choose supplier with documented reason. [Acceptance evidence](acceptance/M26-M39.md#L46) | TESTED |
| [M37-F04](PRODUCT-SPEC-v2.md#L1026) | Contract and deliverables: signed document metadata, amount, deposit and milestones; private files and access control. [Acceptance evidence](acceptance/M26-M39.md#L47) | TESTED |
| [M37-F05](PRODUCT-SPEC-v2.md#L1027) | Payment links: use M36 for deposits and payments; derive outstanding balance, avoid duplicate expense accounting. [Acceptance evidence](acceptance/M26-M39.md#L48) | TESTED |
| [M37-F06](PRODUCT-SPEC-v2.md#L1028) | Delivery acceptance: status and evidence, responsible staff, private evaluation; no public review unless explicitly published. | TESTED |
| [M37-F07](PRODUCT-SPEC-v2.md#L1029) | Reports: vendor commitments/paid balances, upcoming due dates and service completion. [Acceptance evidence](acceptance/M26-M39.md#L49) | TESTED |

## M38 Wedding Timeline & Tasks

[PlanningService](../src/main/java/com/assignment/chamnongdai/service/PlanningService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [planning.py](../src/test/acceptance/planning.py).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V41](../src/main/resources/db/migration/V41__vendor_quotes_and_task_milestones.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql), [V52](../src/main/resources/db/migration/V52__task_planning.sql).

Related acceptance scenarios AT-051. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M38-F01](PRODUCT-SPEC-v2.md#L1045) | Milestone CRUD: name, dates, owner, dependencies, completion rules; preparation stages and ceremony schedule. [Acceptance evidence](acceptance/M26-M39.md#L50) | TESTED |
| [M38-F02](PRODUCT-SPEC-v2.md#L1046) | Task CRUD: title, description, priority, assignee, due/start, milestone, checklist and evidence; authorized edits only. [Acceptance evidence](acceptance/M26-M39.md#L51) | TESTED |
| [M38-F03](PRODUCT-SPEC-v2.md#L1047) | Kanban: TO_DO, IN_PROGRESS, DONE, optional BLOCKED; server validates state transitions; keyboard alternative to drag/drop. [Acceptance evidence](acceptance/M26-M39.md#L52) | TESTED |
| [M38-F04](PRODUCT-SPEC-v2.md#L1048) | Dependencies: no cyclic dependencies; warn/block completion based on configured prerequisite; milestone progress derived from task statuses. | TESTED |
| [M38-F05](PRODUCT-SPEC-v2.md#L1049) | Calendar/timeline: day/week/month, event timezone, deadline filters and overdue indicators. [Acceptance evidence](acceptance/M26-M39.md#L53) | TESTED |
| [M38-F06](PRODUCT-SPEC-v2.md#L1050) | Collaboration: comments and attachments with safe rendering, notifications and assignment history. [Acceptance evidence](acceptance/M26-M39.md#L54) | TESTED |
| [M38-F07](PRODUCT-SPEC-v2.md#L1051) | Reports: completion counts, overdue tasks, readiness linkage for mandatory operational checks (not just score). [Acceptance evidence](acceptance/M26-M39.md#L55) | TESTED |

## M39 Approval Center

[ReviewInboxController](../src/main/java/com/assignment/chamnongdai/controller/ReviewInboxController.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [CustodyService](../src/main/java/com/assignment/chamnongdai/service/CustodyService.java), [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [PlanningReviewsTest](../src/test/java/com/assignment/chamnongdai/service/PlanningReviewsTest.java).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V12](../src/main/resources/db/migration/V12__internal_cash_custody.sql), [V14](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql), [V17](../src/main/resources/db/migration/V17__refund_execution_review.sql), [V55](../src/main/resources/db/migration/V55__emergency_paper_intake.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V77](../src/main/resources/db/migration/V77__adjustment_target_versions.sql), [V78](../src/main/resources/db/migration/V78__planning_review_policies.sql).

Related acceptance scenarios AT-020, AT-027, AT-029, AT-035, AT-036, AT-040, AT-050. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M39-F01](PRODUCT-SPEC-v2.md#L1069) | Unified inbox: pending assigned/eligible approvals, submitted by me, completed/rejected, filters by type/state/date/event, counts from real DB. [Acceptance evidence](acceptance/M26-M39.md#L56) | TESTED |
| [M39-F02](PRODUCT-SPEC-v2.md#L1070) | Typed request targets: activation, digital verification, correction/refund, handover, variance, finalization; budget/expenses/amendment when enabled. [Acceptance evidence](acceptance/M26-M39.md#L57) | TESTED |
| [M39-F03](PRODUCT-SPEC-v2.md#L1071) | Policy: mandatory reviewer permission, maker-checker, configurable sequential/parallel review (P1), no missing reviewer; immutable policy snapshot on submission. [Acceptance evidence](acceptance/M26-M39.md#L58) | IN_PROGRESS |
| [M39-F04](PRODUCT-SPEC-v2.md#L1072) | Request detail: original/proposed values, target version, evidence, actor, reason, status and decision history; redact unnecessary sensitive fields. [Acceptance evidence](acceptance/M26-M39.md#L59) | IN_PROGRESS |
| [M39-F05](PRODUCT-SPEC-v2.md#L1073) | Actions: approve/reject/request revision/cancel, mandatory reason where required; re-submit new version; reject stale or already-decided requests. [Acceptance evidence](acceptance/M26-M39.md#L60) | TESTED |
| [M39-F06](PRODUCT-SPEC-v2.md#L1074) | Execution integration: approved action service performs validated transaction or waits for actual refund/transfer execution; no generic status bypass. [Acceptance evidence](acceptance/M26-M39.md#L61) | TESTED |
| [M39-F07](PRODUCT-SPEC-v2.md#L1075) | Notifications and audit: transactional outbox, actor and decision, pending age and reminders; no duplicate posting from repeat clicks. [Acceptance evidence](acceptance/M26-M39.md#L62) | TESTED |

## M40 Notifications

[NotificationService](../src/main/java/com/assignment/chamnongdai/service/NotificationService.java), [NoticeDeliveryService](../src/main/java/com/assignment/chamnongdai/service/NoticeDeliveryService.java), [PlanningService](../src/main/java/com/assignment/chamnongdai/service/PlanningService.java), [planning.py](../src/test/acceptance/planning.py), [NoticeRecoveryTest](../src/test/java/com/assignment/chamnongdai/service/NoticeRecoveryTest.java).

Schema migrations [V4](../src/main/resources/db/migration/V4__planning_and_private_history.sql), [V5](../src/main/resources/db/migration/V5__notification_outbox.sql), [V46](../src/main/resources/db/migration/V46__family_archives_and_reminders.sql), [V51](../src/main/resources/db/migration/V51__notification_channels.sql), [V84](../src/main/resources/db/migration/V84__notification_delivery_recovery.sql).

Related acceptance scenarios AT-048, AT-060. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M40-F01](PRODUCT-SPEC-v2.md#L1091) | In-app inbox: unread count, read/unread, archive, pagination, scoped links; user sees own notifications only. [Acceptance evidence](acceptance/M40-M48.md#L7) | TESTED |
| [M40-F02](PRODUCT-SPEC-v2.md#L1092) | Trigger events: invitation, assignment, readiness blocker, pending payment/review, decision, cash variance, upcoming event and tasks. [Acceptance evidence](acceptance/M40-M48.md#L8) | TESTED |
| [M40-F03](PRODUCT-SPEC-v2.md#L1093) | Outbox: persist event in business transaction, worker claims with locking, retry/backoff, unique notification/delivery key; failures not rollback confirmed gift. | TESTED |
| [M40-F04](PRODUCT-SPEC-v2.md#L1094) | Channels: in-app default, email when SMTP configured, optional authorized Telegram/SMS provider integration; record actual sent/failed status. [Acceptance evidence](acceptance/M40-M48.md#L9) | IMPLEMENTED |
| [M40-F05](PRODUCT-SPEC-v2.md#L1095) | Preferences: language, opt-in channels, quiet periods, required security notifications; do not disclose gift amounts in external notification previews by default. [Acceptance evidence](acceptance/M40-M48.md#L10) | TESTED |
| [M40-F06](PRODUCT-SPEC-v2.md#L1096) | Templates: localized subject/body, safe variables, no unsafe rich HTML; no tokens/secrets in logs. [Acceptance evidence](acceptance/M40-M48.md#L11) | TESTED |
| [M40-F07](PRODUCT-SPEC-v2.md#L1097) | Admin health: delivery retries, dead-letter review and safe resend with authorization; no duplicate gift transaction. | TESTED |

## M41 Dashboard & Analytics

[AnalyticsService](../src/main/java/com/assignment/chamnongdai/service/AnalyticsService.java), [GiftBookService](../src/main/java/com/assignment/chamnongdai/service/GiftBookService.java), [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V2](../src/main/resources/db/migration/V2__cashier_shift_balance.sql), [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V15](../src/main/resources/db/migration/V15__gift_status_projection.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql).

Related acceptance scenarios AT-008, AT-042, AT-043, AT-057. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M41-F01](PRODUCT-SPEC-v2.md#L1113) | KPI cards: invited households and persons, actual attendees, attendance rate, confirmed distinct gifts, net original USD/KHR, converted estimate, pending count/value, active shifts, variance by currency. [Acceptance evidence](acceptance/M40-M48.md#L12) | TESTED |
| [M41-F02](PRODUCT-SPEC-v2.md#L1114) | Charts: gifts by hour/day, payment method, bride/groom/shared, group, station; all amounts derived from same authorized ledger query and historical snapshot rates. [Acceptance evidence](acceptance/M40-M48.md#L13) | TESTED |
| [M41-F03](PRODUCT-SPEC-v2.md#L1115) | Operational dashboard: cashier own shift/receipts and next action; reception attendance/seating only; finance review queue; owner full authorized view. [Acceptance evidence](acceptance/M40-M48.md#L14) | TESTED |
| [M41-F04](PRODUCT-SPEC-v2.md#L1116) | Global filters: date/time range, event, currency, side, group, method, station, cashier, effective status; query parameters persist across views/export. [Acceptance evidence](acceptance/M40-M48.md#L15) | TESTED |
| [M41-F05](PRODUCT-SPEC-v2.md#L1117) | Time grouping: UTC storage, Asia/Phnom_Penh display and boundaries; explicit handling of zero denominator and empty results; no fake data. [Acceptance evidence](acceptance/M40-M48.md#L16) | TESTED |
| [M41-F06](PRODUCT-SPEC-v2.md#L1118) | Drill-down: click metric/series to relevant filtered table; maintain permission and scope; optional accessible table alternative to charts. [Acceptance evidence](acceptance/M40-M48.md#L17) | TESTED |
| [M41-F07](PRODUCT-SPEC-v2.md#L1119) | Refresh: server render and manual/controlled auto-refresh without duplicate submissions; avoid exposing unauthenticated JSON endpoints; performance indexes and aggregate queries. [Acceptance evidence](acceptance/M40-M48.md#L18) | TESTED |

## M42 Reports & Export

[OperationsReportService](../src/main/java/com/assignment/chamnongdai/service/OperationsReportService.java), [OperationsReportTest](../src/test/java/com/assignment/chamnongdai/service/OperationsReportTest.java), [GiftBookService](../src/main/java/com/assignment/chamnongdai/service/GiftBookService.java), [ReportPdf](../src/main/java/com/assignment/chamnongdai/service/ReportPdf.java), [WorkbookExport](../src/main/java/com/assignment/chamnongdai/service/WorkbookExport.java), [WorkspaceProductTest](../src/test/java/com/assignment/chamnongdai/service/WorkspaceProductTest.java), [ReportExportTest](../src/test/java/com/assignment/chamnongdai/service/ReportExportTest.java), [workflow.py](../src/test/acceptance/workflow.py), [ExportAudit](../src/main/java/com/assignment/chamnongdai/service/ExportAudit.java).

Schema migrations [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V11](../src/main/resources/db/migration/V11__receipt_versions.sql), [V40](../src/main/resources/db/migration/V40__family_links_and_item_inventory.sql), [V48](../src/main/resources/db/migration/V48__private_export_jobs.sql), [V61](../src/main/resources/db/migration/V61__gift_report_filters_and_revisions.sql), [V82](../src/main/resources/db/migration/V82__workspace_export_audit_details.sql).

Related acceptance scenarios AT-041, AT-042, AT-043, AT-045, AT-059. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M42-F01](PRODUCT-SPEC-v2.md#L1135) | Report catalog: wedding summary, gift book, bride/groom/shared, guest directory/attendance/group, invitation/RSVP, seating, payments/method, pending verification, currencies/FX, ledger, cashier/shift/station, handover, reconciliation/variance, adjustment/refund, nonmoney items, historical/outgoing, budget/expense/vendor, user activity, approval/audit and final report. [Acceptance evidence](acceptance/M40-M48.md#L19) | TESTED |
| [M42-F02](PRODUCT-SPEC-v2.md#L1136) | Shared query layer: identical filters, scope, original currency/FX policy, date range and totals across dashboard, report and export; page and grand totals labeled. [Acceptance evidence](acceptance/M40-M48.md#L20) | TESTED |
| [M42-F03](PRODUCT-SPEC-v2.md#L1137) | CSV: UTF-8 BOM when useful, quote correctly, formula-injection mitigation for untrusted text; no secrets/private fields without explicit permission. | TESTED |
| [M42-F04](PRODUCT-SPEC-v2.md#L1138) | XLSX: real workbook via compatible library, typed numeric amounts, Khmer strings, headers/freeze/filter, totals and metadata sheet; no fake .xlsx extension. [Acceptance evidence](acceptance/M40-M48.md#L21) | TESTED |
| [M42-F05](PRODUCT-SPEC-v2.md#L1139) | PDF/print: server-generated PDF or documented supported renderer with Khmer shaping/embedded permitted fonts, page breaks, page numbers, title/event/filters, footer/date, no clipped table. [Acceptance evidence](acceptance/M40-M48.md#L22) | TESTED |
| [M42-F06](PRODUCT-SPEC-v2.md#L1140) | Export jobs: for large reports authorized asynchronous server worker with progress/status, private storage, expiring scoped download and cleanup; synchronous small reports allowed. | TESTED |
| [M42-F07](PRODUCT-SPEC-v2.md#L1141) | Final report snapshot: immutable version with owner approval, scope/parameters/ledger cutoff and reconciled balances; old versions readable after amendments. [Acceptance evidence](acceptance/M40-M48.md#L23) | TESTED |
| [M42-F08](PRODUCT-SPEC-v2.md#L1142) | Export audit: actor/time/type/filter/row count, recheck permission at download, prevent stale grants and public link enumeration. | TESTED |

## M43 Completion & Archive

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [FinanceService](../src/main/java/com/assignment/chamnongdai/service/FinanceService.java), [DatabaseWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/DatabaseWorkflowTest.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V10](../src/main/resources/db/migration/V10__financial_workflows.sql), [V14](../src/main/resources/db/migration/V14__shift_recovery_and_financial_amendments.sql), [V44](../src/main/resources/db/migration/V44__readiness_history.sql), [V53](../src/main/resources/db/migration/V53__readiness_follow_up.sql).

Related acceptance scenarios AT-037, AT-038, AT-039, AT-040. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M43-F01](PRODUCT-SPEC-v2.md#L1158) | Start reconciliation: stop new gifts/shifts and ordinary check-ins/config changes; allow authorized pending verification, cash count, handover and adjustments only. [Acceptance evidence](acceptance/M40-M48.md#L24) | TESTED |
| [M43-F02](PRODUCT-SPEC-v2.md#L1159) | Completion checklist: no pending payments/adjustments/refund execution/handovers/variance review/open shifts; central custody accounted, final report generated and reviewed. [Acceptance evidence](acceptance/M40-M48.md#L25) | TESTED |
| [M43-F03](PRODUCT-SPEC-v2.md#L1160) | Blocker UI: show counts and actionable links; backend re-evaluate in locked transaction; do not rely on readiness percentage. [Acceptance evidence](acceptance/M40-M48.md#L26) | TESTED |
| [M43-F04](PRODUCT-SPEC-v2.md#L1161) | Final report approval: independent finance review then owner completion, immutable version and generated time; no financial posting just for completion. | TESTED |
| [M43-F05](PRODUCT-SPEC-v2.md#L1162) | Archive: read-only event, gift book and report access; preserve historical IDs, audit and authorized downloads; no hard delete. [Acceptance evidence](acceptance/M40-M48.md#L27) | TESTED |
| [M43-F06](PRODUCT-SPEC-v2.md#L1163) | Exceptional amendment (P1): request reason/evidence, independent approval, narrowly scoped allowed operation, compensating entries and new snapshot/version; do not reopen general edits. | TESTED |
| [M43-F07](PRODUCT-SPEC-v2.md#L1164) | Cancellation: only eligible unposted events, reason and retained history; active events with money must reconcile. [Acceptance evidence](acceptance/M40-M48.md#L28) | TESTED |

## M44 Audit Logs

[WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [EventController](../src/main/java/com/assignment/chamnongdai/controller/EventController.java), [AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java), [workflow.py](../src/test/acceptance/workflow.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V49](../src/main/resources/db/migration/V49__audit_correlation.sql).

Related acceptance scenarios AT-026, AT-045, AT-046. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M44-F01](PRODUCT-SPEC-v2.md#L1180) | Capture account, authentication, membership/role, event, guest, attendance, payment, gift, cash, approval, settings and export actions with actor, target, scope and UTC timestamp. [Acceptance evidence](acceptance/M40-M48.md#L29) | IN_PROGRESS |
| [M44-F02](PRODUCT-SPEC-v2.md#L1181) | Sanitized before/after values and reason for sensitive edits, request correlation ID, outcome; never credentials, full tokens, password hash or unnecessary private data. [Acceptance evidence](acceptance/M40-M48.md#L30) | IN_PROGRESS |
| [M44-F03](PRODUCT-SPEC-v2.md#L1182) | Append-only DB controls and service permissions; failure to persist critical financial audit aborts financial transaction. | TESTED |
| [M44-F04](PRODUCT-SPEC-v2.md#L1183) | Directory/detail: filter actor/action/module/target/date, stable pagination; accessible event-only and platform-only views. [Acceptance evidence](acceptance/M40-M48.md#L31) | TESTED |
| [M44-F05](PRODUCT-SPEC-v2.md#L1184) | Export and access: separate permission, mask data, track audit report access/export; platform admin metadata only. [Acceptance evidence](acceptance/M40-M48.md#L32) | TESTED |
| [M44-F06](PRODUCT-SPEC-v2.md#L1185) | Retention and integrity: documented retention policy, restricted backup/maintenance, anomaly detection; no promise of immutability against privileged DBA. [Acceptance evidence](acceptance/M40-M48.md#L33) | TESTED |

## M45 Super Admin & Admin

[AdminController](../src/main/java/com/assignment/chamnongdai/controller/AdminController.java), [PlatformService](../src/main/java/com/assignment/chamnongdai/service/PlatformService.java), [platform.py](../src/test/acceptance/platform.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V20](../src/main/resources/db/migration/V20__platform_services.sql), [V23](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql), [V70](../src/main/resources/db/migration/V70__delegated_administration.sql), [V72](../src/main/resources/db/migration/V72__maintenance_windows.sql).

Related acceptance scenarios AT-002, AT-005, AT-052, AT-054, AT-060. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M45-F01](PRODUCT-SPEC-v2.md#L1203) | Separate admin layout and dashboard: real total/enabled users, event counts by state, workspace counts, registration trend; subscription/support stats only once modules enabled. [Acceptance evidence](acceptance/M40-M48.md#L34) | TESTED |
| [M45-F02](PRODUCT-SPEC-v2.md#L1204) | Account management: delegate M04, protect admin roles, no self/last Super Admin disable, invite and revoke safely. [Acceptance evidence](acceptance/M40-M48.md#L35) | TESTED |
| [M45-F03](PRODUCT-SPEC-v2.md#L1205) | Workspace/event metadata directory: status, owner/contact as permitted, support triage; no automatic private gift totals or guest roster. [Acceptance evidence](acceptance/M40-M48.md#L36) | TESTED |
| [M45-F04](PRODUCT-SPEC-v2.md#L1206) | Master data and role management: scoped access to M05/M09/M46; Super Admin only sensitive global configuration. [Acceptance evidence](acceptance/M40-M48.md#L37) | TESTED |
| [M45-F05](PRODUCT-SPEC-v2.md#L1207) | Support inbox: contact requests, status OPEN/IN_PROGRESS/RESOLVED, assignment, comments and privacy-aware data; no hidden impersonation. | TESTED |
| [M45-F06](PRODUCT-SPEC-v2.md#L1208) | Operational system health: application/DB status, migration version, worker backlog, last backup; no secret values or raw stack traces exposed. | TESTED |
| [M45-F07](PRODUCT-SPEC-v2.md#L1209) | Admin audit and exports: role-restricted filters, counts and action history; log configuration changes. | TESTED |
| [M45-F08](PRODUCT-SPEC-v2.md#L1210) | Maintenance mode: explicit confirmation, public notice, protect active event operations; prefer graceful scheduled change; do not silently interrupt financial commit. [Acceptance evidence](acceptance/M40-M48.md#L38) | TESTED |

## M46 System Settings & Master Data

[PlatformService](../src/main/java/com/assignment/chamnongdai/service/PlatformService.java), [CeremonyService](../src/main/java/com/assignment/chamnongdai/service/CeremonyService.java), [WeddingService](../src/main/java/com/assignment/chamnongdai/service/WeddingService.java), [BrandingController](../src/main/java/com/assignment/chamnongdai/controller/BrandingController.java), [route_permissions.py](../src/test/acceptance/route_permissions.py).

Schema migrations [V3](../src/main/resources/db/migration/V3__workspaces_and_ceremonies.sql), [V7](../src/main/resources/db/migration/V7__workspace_transfer_and_schedule.sql), [V23](../src/main/resources/db/migration/V23__profile_and_platform_settings.sql), [V43](../src/main/resources/db/migration/V43__ceremony_operating_settings.sql), [V45](../src/main/resources/db/migration/V45__receipt_access_and_ceremony_fields.sql), [V54](../src/main/resources/db/migration/V54__vendor_and_budget_controls.sql), [V83](../src/main/resources/db/migration/V83__platform_brand_assets.sql).

Related acceptance scenarios AT-024, AT-052, AT-055. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M46-F01](PRODUCT-SPEC-v2.md#L1226) | General branding: application name/logo/contact, color palette, receipt and invitation templates; validate assets and contrast. | TESTED |
| [M46-F02](PRODUCT-SPEC-v2.md#L1227) | Localization: English/Khmer default and switching, timezone/date/number formats; settings precedence platform -> workspace -> event -> user where applicable. [Acceptance evidence](acceptance/M40-M48.md#L39) | TESTED |
| [M46-F03](PRODUCT-SPEC-v2.md#L1228) | Master data: ceremony type, guest relation/group defaults, payment methods, currencies, item/expense categories; stable codes, localized labels, active flag. [Acceptance evidence](acceptance/M40-M48.md#L40) | TESTED |
| [M46-F04](PRODUCT-SPEC-v2.md#L1229) | Financial settings: accepted currencies, FX policy, receipt numbering, rounding, cash review policy; critical changes versioned and validate event state. [Acceptance evidence](acceptance/M40-M48.md#L41) | TESTED |
| [M46-F05](PRODUCT-SPEC-v2.md#L1230) | Approval/notification settings: route eligible reviewers, channel configuration, template language and retention; maker-checker cannot be disabled by ordinary event setting. [Acceptance evidence](acceptance/M40-M48.md#L42) | TESTED |
| [M46-F06](PRODUCT-SPEC-v2.md#L1231) | File settings: allowlisted types, size/count, storage endpoint and retention; secrets from environment not editable plaintext. [Acceptance evidence](acceptance/M40-M48.md#L43) | TESTED |
| [M46-F07](PRODUCT-SPEC-v2.md#L1232) | Security/retention: session policy, rate limits, archive rules and approved privacy policy; protect referenced historical data. [Acceptance evidence](acceptance/M40-M48.md#L44) | TESTED |
| [M46-F08](PRODUCT-SPEC-v2.md#L1233) | Settings history: before/after sanitized values, scope, actor, effective date; reset to inherited default with explicit confirmation. [Acceptance evidence](acceptance/M40-M48.md#L45) | TESTED |

## M47 Security, Backup & Recovery

[SecurityConfig](../src/main/java/com/assignment/chamnongdai/security/SecurityConfig.java), [Access](../src/main/java/com/assignment/chamnongdai/security/Access.java), [PrivateImageService](../src/main/java/com/assignment/chamnongdai/service/PrivateImageService.java), [PaperIntakeService](../src/main/java/com/assignment/chamnongdai/service/PaperIntakeService.java), [PaperIntakeTest](../src/test/java/com/assignment/chamnongdai/service/PaperIntakeTest.java), [LegacyUpgradeTest](../src/test/java/com/assignment/chamnongdai/service/LegacyUpgradeTest.java), [run.py](../src/test/acceptance/run.py), [production.py](../src/test/acceptance/production.py), [TenantRouteGuard](../src/main/java/com/assignment/chamnongdai/security/TenantRouteGuard.java), [RouteSecurityTest](../src/test/java/com/assignment/chamnongdai/security/RouteSecurityTest.java), [route_permissions.py](../src/test/acceptance/route_permissions.py).

Schema migrations [V1](../src/main/resources/db/migration/V1__schema.sql), [V42](../src/main/resources/db/migration/V42__private_evidence.sql), [V48](../src/main/resources/db/migration/V48__private_export_jobs.sql), [V55](../src/main/resources/db/migration/V55__emergency_paper_intake.sql), [V76](../src/main/resources/db/migration/V76__protected_roles_and_grants.sql), [V79](../src/main/resources/db/migration/V79__private_variance_evidence.sql).

Related acceptance scenarios AT-044, AT-045, AT-046, AT-047, AT-056, AT-058, AT-059, AT-060. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M47-F01](PRODUCT-SPEC-v2.md#L1249) | Authentication/authorization hardening: CSRF, session fixation defense, revocation, rate limits, protected admin bootstrap, least privilege and event ownership checks on all endpoints. | TESTED |
| [M47-F02](PRODUCT-SPEC-v2.md#L1250) | Database integrity: prepared SQL, scoped FKs, check/unique constraints, transactional locks, separate migration/runtime roles, immutable financial tables, connection pool limits. [Acceptance evidence](acceptance/M40-M48.md#L46) | TESTED |
| [M47-F03](PRODUCT-SPEC-v2.md#L1251) | Web security: HTTPS, secure cookies, CSP/headers, output escaping, rich-text sanitization, safe redirects, no directory listing, dependency scanning and no secrets in logs. [Acceptance evidence](acceptance/M40-M48.md#L47) | TESTED |
| [M47-F04](PRODUCT-SPEC-v2.md#L1252) | File security: private storage outside public static directory, random object keys, MIME/signature validation, size/decompression limits, malware scanning when available, access on every download. [Acceptance evidence](acceptance/M40-M48.md#L48) | TESTED |
| [M47-F05](PRODUCT-SPEC-v2.md#L1253) | Backup: scheduled PostgreSQL pg_dump or managed PITR, encrypted storage, retention policy, backup metadata and alerts; never store live backup in public web root. [Acceptance evidence](acceptance/M40-M48.md#L49) | IMPLEMENTED |
| [M47-F06](PRODUCT-SPEC-v2.md#L1254) | Restore drill: restore into isolated DB, verify schema, record counts, ledger sums, access and attachments; document recovery steps, actual RPO/RTO achieved. | TESTED |
| [M47-F07](PRODUCT-SPEC-v2.md#L1255) | Observability: safe structured logs/correlation IDs, health metrics, alerting for DB/worker errors and disk/backup failure; restricted management endpoints. [Acceptance evidence](acceptance/M40-M48.md#L50) | IMPLEMENTED |
| [M47-F08](PRODUCT-SPEC-v2.md#L1256) | Privacy: minimum PII, scoped exports, retention/anonymization where permitted, audit and incident response; prohibit demo data/credentials in production. [Acceptance evidence](acceptance/M40-M48.md#L51) | IMPLEMENTED |
| [M47-F09](PRODUCT-SPEC-v2.md#L1257) | Network outage: online-first, visible error, preserve original request key for safe retry, emergency paper log with later reviewed import; offline sync deferred until robust conflict tests. [Acceptance evidence](acceptance/M40-M48.md#L52) | TESTED |

## M48 Subscription & Billing

[BillingService](../src/main/java/com/assignment/chamnongdai/service/BillingService.java), [BillingWorkflowTest](../src/test/java/com/assignment/chamnongdai/service/BillingWorkflowTest.java), [platform.py](../src/test/acceptance/platform.py), [PlanEntitlementsTest](../src/test/java/com/assignment/chamnongdai/service/PlanEntitlementsTest.java).

Schema migrations [V22](../src/main/resources/db/migration/V22__workspace_billing.sql), [V24](../src/main/resources/db/migration/V24__billing_terms.sql), [V71](../src/main/resources/db/migration/V71__scheduled_plan_changes.sql), [V80](../src/main/resources/db/migration/V80__optional_plan_features.sql).

Related acceptance scenarios AT-052, AT-053, AT-054. See the [scenario results](V2-ACCEPTANCE.md).

| Requirement | Outcome required | Status |
|---|---|---|
| [M48-F01](PRODUCT-SPEC-v2.md#L1275) | Plan CRUD/versioning: Free, Personal, Pro, Business; published features, event/staff/guest/export limits and currency/prices configured by owner, not invented in code. | TESTED |
| [M48-F02](PRODUCT-SPEC-v2.md#L1276) | Entitlements: centrally enforce server-side feature/usage limits in transactions; UI explains limits; historical read/export access policy preserves customer records. | TESTED |
| [M48-F03](PRODUCT-SPEC-v2.md#L1277) | Subscription lifecycle: TRIAL, ACTIVE, PAST_DUE, CANCELLED, EXPIRED; effective dates and renewal policy; clear user consent to paid plan/changes. [Acceptance evidence](acceptance/M40-M48.md#L53) | TESTED |
| [M48-F04](PRODUCT-SPEC-v2.md#L1278) | Billing invoice: number, workspace, plan version, price/currency, tax fields only per approved policy, invoice status, actual payment reference and PDF. [Acceptance evidence](acceptance/M40-M48.md#L54) | TESTED |
| [M48-F05](PRODUCT-SPEC-v2.md#L1279) | Payment integration: use authorized billing provider only after credentials/contract/configuration; signed callbacks, unique event IDs and reconciliation; manual verified payment fallback if business approves. | BLOCKED_EXTERNAL |
| [M48-F06](PRODUCT-SPEC-v2.md#L1280) | Upgrade/downgrade/cancel: preview effective date and price/proration policy; preserve records; no deletion or sudden interruption of active wedding recording due to billing without explicit policy. | TESTED |
| [M48-F07](PRODUCT-SPEC-v2.md#L1281) | Promotions/trial limits: validated code, expiry, redemption count and eligibility; no bypass of entitlements. [Acceptance evidence](acceptance/M40-M48.md#L55) | TESTED |
| [M48-F08](PRODUCT-SPEC-v2.md#L1282) | Admin revenue reports: actual confirmed platform billing payments only, separate from customer wedding gifts, refunds and outstanding invoices. [Acceptance evidence](acceptance/M40-M48.md#L56) | TESTED |
