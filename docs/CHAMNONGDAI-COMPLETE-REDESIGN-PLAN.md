# ChamNongDai complete redesign plan

## Scope and preservation

Audit the actual MVC product, preserve current uncommitted QR/payment/UI work, and change presentation without replacing Store, authorization, CSRF, payment verification, private storage, or migrations. No production database or .env changes.

## Findings

- Login dashboard is an event directory; most features require opening an event first. Add a permission-aware feature directory directly to each event card.
- Event navigation repeats many destinations and hides others in dropdowns. Use a compact flat frequent-use sidebar and a visible feature directory; preserve specialty workflows in the directory.
- Guest tools are collapsed and the guest editor appears after the directory. Keep tools visible and place guest creation before the results.
- Tasks render status groups vertically. Convert to responsive columns with real completion progress and direct creation/milestone anchors.
- Planning mixes budgets, revisions, expenses, vendors and contracts in one long page. Add direct section navigation and stable anchors without removing approval forms.
- Attendance totals are prose. Use database-backed visual summary cards and an accessible native progress meter; do not infer absence from missing check-ins.
- Seating has actual capacity and occupied counts. Visualize those counts and retain keyboard-accessible assignment forms.
- Shared CSS has several competing generations. Introduce a final scoped product stylesheet and consistent tokens; keep landing, print, invitation and public payment layouts safe.
- Memories already provides authorized thumbnails, media preview and upload progress. Retain those working workflows and improve shared surfaces.
- Admin overview already has actual aggregate data and dedicated controls. Extend the coherent visual system to every admin child page without exposing customer media or financial data.
- Landing and auth already have local illustrations, real forms and bilingual copy. Refine their visual treatment while retaining honest asset disclosure.

## Phases and verification

1. Audit templates, route declarations, model bindings, shared assets and both translation bundles (inventory below).
2. Add reusable tokens, controls, navigation and responsive module layouts.
3. Put direct module destinations on the login dashboard, flatten sidebar and event navigation; preserve role and ceremony feature gates.
4. Improve guest, attendance, invitations, seating, gifts, QR/payments, planning, tasks, media, family, workspace and settings layouts using their existing models/actions.
5. Apply a distinct platform administration treatment to existing admin routes.
6. Run Maven render/locale/security and existing regression tests; run available headless browser checks at 375, 390, 768, 1024 and 1440 pixels in both languages. Record actual results and limits separately.

## Template and model-binding inventory

| Template | Forms | Tables | Primary sections / existing message bindings |
|---|---:|---:|---|
| admin\account.html | 4 | 0 | ${person.display_name}, #{admin.account.detail}, #{admin.account.history}, #{ui.platform.role}, #{admin.delegation}, #{admin.grant.history} |
| admin\audit.html | 1 | 1 | #{ui.platform.audit.trail} |
| admin\billing.html | 3 | 0 | #{ui.billing.desk}, #{ui.confirmed.platform.payments}, #{billing.refunds}, #{ui.outstanding.invoices}, #{format.inv(${#strings.toString(i.id)},${#strings.toString(i.name)},${#strings.toString(i.currency)},${#strings.toString(i.total)})}, #{ui.promotions} |
| admin\bulk.html | 1 | 0 | #{ui.review.account.changes} |
| admin\ceremony-types.html | 5 | 0 | #{ui.ceremony.types}, #{ui.add.ceremony.type}, #{ui.configured.types}, ${t.name_en+' · '+t.name_km}, #{ui.add.ceremony.field}, #{event.group.templates}, #{type.template}, ${#locale.language=='km'?t.name_km:t.name_en} |
| admin\content.html | 2 | 0 | #{ui.public.content}, #{ui.versions}, #{format.v(${#strings.toString(d.title)},${#strings.toString(d.page)},${#strings.toString(d.locale)},${#strings.toString(d.id)})} |
| admin\directory.html | 1 | 1 | #{ui.workspace.and.event.directory} |
| admin\health.html | 0 | 0 | #{ui.service.health}, #{health.alerts} |
| admin\index.html | 5 | 1 | #{ui.platform.administration}, #{admin.registration.trend}, #{ui.event.status}, #{ui.user.directory}, #{ui.manage}, #{ui.update.selected.clients}, #{ui.invite.an.account} |
| admin\notice-deliveries.html | 1 | 1 | #{ui.notification.deliveries} |
| admin\overview.html | 0 | 2 | #{super.title}, #{super.growth.title}, #{super.chart.values}, #{super.plans.title}, #{super.billing.title}, #{super.events.title}, #{super.upcoming.title}, #{super.accounts.title}, #{super.activity.title} |
| admin\plans.html | 3 | 0 | #{ui.plan.catalog}, #{ui.plan.versions} |
| admin\retention.html | 1 | 0 | #{retention.title} |
| admin\role-catalog.html | 1 | 1 | ${#messages.msg(permissions ? 'roles.catalog.grants' : 'roles.catalog')} |
| admin\settings.html | 7 | 0 | #{ui.platform.settings}, #{branding.appearance}, #{ui.restore.default}, #{ui.settings.history}, #{maintenance.window} |
| admin\support.html | 1 | 1 | #{ui.support.inbox} |
| admin\ticket.html | 1 | 0 | ${ticket.subject} |
| audit\anomalies.html | 0 | 0 | #{audit.signals}, ${@uiText.code(s.signal,#locale)} |
| audit\detail.html | 0 | 0 | #{audit.record}, #{audit.before}, #{audit.after}, #{ui.reason} |
| auth\login.html | 1 | 0 | #{auth.sign.in.account} |
| auth\mfa.html | 3 | 0 | #{ui.two.factor.authentication}, #{ui.save.your.recovery.codes} |
| auth\recovery.html | 2 | 0 | ${route == '/verify-email' or route == '/resend-verification' ? #messages.msg('ui.verify.email') : #messages.msg('ui.reset.password')} |
| auth\register.html | 1 | 0 | #{ui.create.account} |
| dashboard\calendar.html | 1 | 1 | #{ui.ceremony.calendar} |
| dashboard\index.html | 2 | 0 | #{ui.my.weddings}, #{guide.first}, ${e.name}, #{design.no.results}, #{ui.your.first.wedding.starts.here}, #{dash.activity}, #{dash.milestones}, #{ui.respond.to.a.staff.invitation} |
| dashboard\new-event.html | 1 | 0 | #{ui.create.wedding}, #{ui.ceremony.details}, #{event.options} |
| dashboard\notice-settings.html | 1 | 0 | #{ui.notification.preferences} |
| dashboard\notifications.html | 3 | 0 | #{ui.notifications}, ${@uiText.message(n.message,#locale)}, #{relay.channels} |
| dashboard\phone.html | 2 | 0 | #{phone.manage}, #{phone.request}, #{phone.confirm} |
| dashboard\profile.html | 8 | 0 | #{ui.my.profile}, #{ui.change.password}, #{ui.contact.details.and.language}, #{ui.account.security}, #{ui.active.sessions}, #{ui.private.profile.photo}, #{ui.account.changes}, #{ui.change.account.email}, #{ui.close.my.account} |
| dashboard\review-detail.html | 5 | 0 | /${@uiText.code(request.type,#locale)} #${request.id}/, #{review.votes}, #{review.posted}, #{review.policy.snapshot}, #{audit.before}, #{review.revision.original}, #{review.revision.history}, #{review.revision.original}, #{review.revision.updated} |
| dashboard\reviews.html | 1 | 0 | #{review.inbox} |
| error\400.html | 0 | 0 | #{ui.invalid.request} |
| error\403.html | 0 | 0 | #{ui.access.denied} |
| error\404.html | 0 | 0 | #{ui.page.not.found} |
| error\500.html | 0 | 0 | #{ui.something.went.wrong} |
| event\analytics.html | 1 | 2 | #{ui.event.analytics}, #{analytics.eventOperations} |
| event\approvals.html | 7 | 4 | #{ui.bank.and.qr.verification}, #{ui.corrections.and.refunds}, #{ui.cash.handovers}, #{ui.cash.variances}, #{ui.refunds.awaiting.return}, #{ui.abandoned.shift.recovery}, #{format.shift(${#strings.toString(r.shift_id)})}, #{ui.refund.investigations}, #{format.gift(${#strings.toString(r.gift_id)},${#strings.toString(r.delta)},${#strings.toString(r.currency)})}, #{gift.identity.title} |
| event\attendance.html | 2 | 1 | #{ui.attendance}, #{ui.reception.totals}, #{ui.check.in.a.walk.in}, #{ui.attendance.log} |
| event\audit.html | 1 | 1 | #{ui.event.audit.trail} |
| event\bank-qr.html | 4 | 0 | #{bank.qr}, /${r.bank_name} · ${r.account_suffix} · ${r.currency}/ |
| event\bank.html | 4 | 1 | #{ui.receiving.accounts}, #{ui.bank.statement.reconciliation}, #{ui.latest.200.statement.lines}, #{bank.health} |
| event\cash-history.html | 1 | 2 | #{cash.history}, #{cash.history.columns}, #{cash.count.history} |
| event\cash.html | 8 | 3 | #{ui.open.cashier.shift}, #{ui.count.and.close}, #{cash.notes.enter}, #{ui.transfer.cash}, #{ui.destination}, #{ui.central.cash.custody}, #{ui.cashier.shifts}, #{ui.recover.abandoned.shift}, #{ui.handover.history}, #{cash.notes.history} |
| event\chamnongdai.html | 3 | 1 | #{chn.title}, #{give.owner.title}, #{chn.quick.title}, #{chn.waiting.title}, #{chn.empty} |
| event\decision-policies.html | 1 | 0 | #{review.policy.title}, #{review.policy.staff}, #{review.policy.current} |
| event\digital-entry.html | 0 | 0 |  |
| event\expense-search.html | 0 | 2 | #{ui.expenses}, #{expense.original.totals} |
| event\export-jobs.html | 1 | 1 | #{ui.private.workbook.exports}, #{ui.your.recent.exports} |
| event\files.html | 2 | 0 | #{ui.private.images}, #{ui.attach.an.image} |
| event\gift-detail.html | 9 | 3 | ${#messages.msg('ui.gift.f5dc82') + gift.id}, ${gift.giver_name}, #{ui.receipt.versions}, #{ui.payment.lines}, #{ui.request.correction.refund}, #{ui.request.post.close.digital.recording.amendment}, #{ui.non.monetary.gifts}, #{ui.correction.and.refund.history}, #{adjustment.revise}, #{ui.report.an.uncertain.or.failed.return}, #{ui.immutable.ledger}, #{ui.share.a.private.receipt}, #{gift.identity.title} |
| event\gifts.html | 1 | 1 | #{ui.digital.gift.book}, #{gift.filters.matched} |
| event\group-preview.html | 1 | 0 | #{guest.review.changes}, ${preview.action=='ARCHIVE' ? #messages.msg('guest.preview.archive') : #messages.msg('guest.preview.restore')}, #{format.move.guests.to(${#strings.toString(#lists.size(preview.records))},${#strings.toString(preview.name)})} |
| event\groups.html | 3 | 2 | #{ui.groups.and.relationships}, #{ui.guest.groups}, #{ui.edit.group}, #{ui.relationship.labels}, #{ui.net.gifts.by.group.at.receipt} |
| event\guest-detail.html | 1 | 0 | #{ui.guest.profile}, ${guest.name}, #{ui.attendance.history}, #{ui.rsvp.history}, #{ui.recorded.gifts} |
| event\guest-import.html | 2 | 1 | #{ui.guest.import}, #{ui.upload.a.guest.list}, #{ui.import.preview}, #{ui.your.recent.imports} |
| event\guests.html | 10 | 0 | #{ui.guest.operations}, #{ui.scan.a.check.in.card}, #{ui.guest.directory}, #{guest.filters}, #{guest.more}, #{guest.empty.add}, ${editing != null ? #messages.msg('ui.edit.guest') : #messages.msg('ui.register.guest')}, #{ui.guest.groups}, #{ui.bulk.import.from.excel.tsv} |
| event\handover-receipt.html | 0 | 0 | #{cash.transfer.receipt} |
| event\invitations.html | 11 | 1 | #{ui.invitations.and.rsvp}, #{ui.private.guest.link}, #{ui.publish.invitation.details}, #{ui.preview.guest.card}, ${editor.heading}, #{ui.optional.bank.instructions}, #{ui.rsvp.directory}, #{ui.invitation.email.consent}, #{ui.preview.email}, #{guest.telegram.share}, #{ui.enter.response} |
| event\item-custody.html | 5 | 0 | #{inventory.custody}, #{item.held}, ${b.description}, #{item.start}, #{item.legacy}, /${b.description} · ${b.available} ${#messages.msg('inventory.unit.'+b.unit)} · ${b.recipient ?: ''}/, #{item.pending}, #{item.history} |
| event\item-transfer-form.html | 1 | 0 | /${#messages.msg('item.kind.'+r.kind)} · ${r.description}/ |
| event\items.html | 4 | 1 | #{ui.non.monetary.gifts}, ${i.description}, #{ui.update.inventory}, #{ui.item.categories} |
| event\journal.html | 1 | 1 | ${isLedger ? #messages.msg('ui.financial.ledger') : #messages.msg('ui.payment.directory')} |
| event\memories.html | 3 | 0 | #{memory.title}, #{memory.add}, #{memory.empty}, #{memory.manage} |
| event\overview.html | 5 | 1 | #{dash.title}, #{nav.group.chn}, #{nav.group.wedding}, #{nav.group.planning}, #{nav.group.memories}, #{design.nav.operations}, #{design.nav.reports}, #{nav.group.workspace}, #{ui.wedding.lifecycle}, #{ui.readiness.checks}, #{ui.reconciliation}, #{ui.cancel.event}, #{ui.event.details}, #{ui.edit.event}, #{ui.gifts.by.wedding.side}, #{ownership.title} |
| event\paper-intake.html | 3 | 0 | #{paper.title}, #{paper.transcribe}, #{paper.register}, ${r.paper_code+' · '+r.name} |
| event\payments.html | 1 | 2 | #{pay.title}, ${c.provider == 'ABA'} ? #{pay.aba} : #{pay.acleda}, #{pay.summary}, #{pay.recent} |
| event\planning-reviews.html | 2 | 0 | #{planning.review.policy}, #{planning.review.history}, ${r.label} |
| event\planning.html | 19 | 1 | #{ui.budget.and.expenses}, #{ui.budget.by.category}, #{plan.controls}, #{ui.submit.budget.allocation}, #{ui.submit.expense}, #{ui.budget.revisions}, #{ui.expenses.and.payments}, ${e.description}, #{ui.record.actual.payment}, #{ui.record.an.actual.vendor.return}, #{ui.vendors}, #{ui.add.vendor}, #{ui.quotations.and.deliveries}, ${r.name+' · '+r.currency+' '+r.amount}, #{plan.contract}, #{ui.add.quotation}, #{ui.gifts.less.actual.expenses}, #{ui.expense.transactions} |
| event\qr.html | 0 | 0 | #{give.owner.title} |
| event\rates.html | 3 | 1 | #{rate.schedule}, #{ui.accounting.rate.history}, #{rate.postings} |
| event\receipt.html | 1 | 0 | #{ui.gift.acknowledgment.f7fa98}, ${receipt.event_name}, ${receipt.giver} |
| event\record.html | 3 | 1 | #{ui.record.a.gift.a8fcb8}, #{capture.walkin}, #{chn.declared.title}, #{ui.physical.cash}, #{ui.digital.payment} |
| event\report-catalog.html | 1 | 1 | #{catalog.title}, ${#messages.msg('catalog.'+report.name())} |
| event\reports.html | 3 | 2 | #{ui.wedding.financial.report}, #{ui.payment.method.totals}, #{ui.complete.gift.book}, #{ui.cash.at.reconciliation}, #{ui.final.report.versions}, #{format.report(${#strings.toString(r.id)},${#strings.toString(r.origin)})}, #{ui.post.close.digital.recording.amendments}, #{format.gift.report(${#strings.toString(a.gift_id)},${#strings.toString(a.prior_report_id)})}, #{ui.accounting.rate.history} |
| event\roles.html | 6 | 1 | #{ui.event.permissions}, #{ui.read.access.roles}, ${r.name}, #{ui.edit.permissions}, #{roles.copy}, #{ui.create.role}, #{ui.assignments}, #{roles.effective} |
| event\seating-print.html | 0 | 1 | #{ui.printable.seating.directory}, #{ui.assigned.seats.by.guest.group} |
| event\seating.html | 5 | 1 | #{ui.seating.plan}, #{ui.tables}, #{ui.edit.table}, #{ui.guest.seating} |
| event\setup.html | 6 | 0 | ${event.name}, #{ui.operating.settings}, #{ui.private.ceremony.profile}, #{ui.ceremony.fields}, #{ui.staff.schedule}, #{ui.duplicate.ceremony.setup} |
| event\shift-receipts.html | 0 | 1 | #{shift.original.receipts} |
| event\station-form.html | 1 | 0 |  |
| event\stations.html | 2 | 0 | #{station.directory}, /${s.code} · ${s.name}/, #{station.edit}, #{station.create} |
| event\tasks.html | 9 | 0 | #{ui.ceremony.tasks}, #{ui.task.board}, ${@uiText.code(column,#locale)}, ${t.readiness_check != null ? @uiText.message(t.title,#locale) : t.title}, #{ui.comments}, #{task.checks}, #{ui.update.task}, #{schedule.assignments}, #{ui.assign.task}, #{ui.milestones} |
| event\team.html | 10 | 1 | #{ui.event.team}, #{ui.recording.stations}, #{ui.invite.a.staff.member}, #{ownership.title} |
| fragments\adjustment.html | 0 | 0 |  |
| fragments\admin-icon.html | 0 | 0 |  |
| fragments\admin-sidebar.html | 0 | 0 |  |
| fragments\alerts.html | 0 | 0 |  |
| fragments\auth-layout.html | 1 | 0 | #{auth.cover.title} |
| fragments\event-nav.html | 0 | 0 | ${event.name}, #{design.nav.operations}, #{design.nav.planning}, #{design.nav.reports} |
| fragments\footer.html | 0 | 0 | #{footer.col.product}, #{footer.col.company}, #{footer.col.legal} |
| fragments\gift-filters.html | 0 | 0 |  |
| fragments\header.html | 2 | 0 |  |
| fragments\layout.html | 0 | 0 |  |
| fragments\nav-icons.html | 0 | 0 |  |
| fragments\presentation.html | 1 | 0 | #{pref.display} |
| fragments\qr-panel.html | 2 | 0 | ${event.name}, ${event.name}, #{give.owner.recent} |
| fragments\readiness.html | 1 | 0 | #{ready.history} |
| fragments\shift-custody.html | 2 | 1 | #{shift.closing}, #{shift.withdraw} |
| fragments\sidebar.html | 0 | 0 | #{nav.group.overview}, #{nav.group.wedding}, #{nav.group.chn}, #{design.nav.operations}, #{nav.group.planning}, #{nav.group.memories}, #{design.nav.reports}, #{nav.group.workspace} |
| fragments\super-admin.html | 3 | 0 |  |
| fragments\task-schedule.html | 3 | 0 | #{schedule.calendar}, #{schedule.dependencies}, ${m.name} |
| fragments\transfer-replacement.html | 1 | 0 | #{digital.replace} |
| fragments\wedding-icon.html | 0 | 0 |  |
| fragments\workspace-brand.html | 1 | 0 | #{space.brand} |
| public\about.html | 0 | 0 | ${document.title}, #{ui.preserve.the.tradition.simplify.the.process} |
| public\contact.html | 1 | 0 | #{nav.contact} |
| public\give-pay.html | 0 | 0 | #{give.unavailable}, #{give.pay.title}, #{give.pay.paid}, #{give.pay.waiting}, #{give.pay.failed} |
| public\give.html | 3 | 0 | #{give.unavailable}, ${eventInfo.name}, #{give.thanks} |
| public\home.html | 0 | 0 | #{wedding.home.people.title}, #{wedding.home.people.couple.title}, #{wedding.home.people.parents.title}, #{wedding.home.people.team.title}, #{wedding.home.people.helpers.title}, #{wedding.home.how.title}, #{wedding.home.step1.title}, #{wedding.home.step2.title}, #{wedding.home.step3.title}, #{wedding.home.step4.title}, #{wedding.home.features.title}, #{wedding.home.preview.dashboard}, #{wedding.home.preview.guests}, #{wedding.home.preview.gifts}, #{wedding.home.preview.invitations}, #{wedding.home.preview.attendance}, #{wedding.home.preview.budget}, #{wedding.home.preview.memories}, #{wedding.home.preview.reports}, #{wedding.home.memories.title}, #{wedding.home.faq.title}, #{wedding.home.faq.q1}, #{wedding.home.faq.q2}, #{wedding.home.faq.q3}, #{wedding.home.faq.q4}, #{wedding.home.final.title} |
| public\invitation.html | 4 | 0 | ${invitation.heading}, #{ui.reception.check.in.card}, #{ui.optional.bank.instructions}, #{ui.your.rsvp} |
| public\page.html | 1 | 0 | ${document.title}, ${page == 'terms'} ? #{nav.terms} : #{nav.privacy}, #{nav.about}, #{landing.features.title}, #{__${'landing.feature.'+card+'.title'}__}, #{design.nav.reports}, ${page == 'faq'} ? #{landing.faq.title} : #{nav.help}, ${topic[0]}, #{help.still} |
| public\pricing.html | 0 | 0 | #{nav.pricing}, #{__${'pricing.plan.'+plan.code}__} |
| public\shared-receipt.html | 2 | 0 | #{ui.open.your.private.receipt}, #{ui.gift.acknowledgment.f7fa98}, ${receipt.event_name} |
| settings\master.html | 1 | 1 | #{settings.master}, #{settings.changes} |
| settings\preferences.html | 5 | 0 | #{settings.title}, ${#messages.msg('settings.scope.'+scope.name)}, ${#messages.msg('settings.key.'+v.setting)}, #{settings.financial}, #{settings.financial.history}, #{settings.operating}, #{settings.changes} |
| workspace\billing.html | 2 | 0 | #{ui.workspace.billing}, #{ui.subscription}, #{entitlement.options}, #{ui.invoices}, #{ui.cancel.plan.or.open.invoice} |
| workspace\detail.html | 8 | 0 | #{space.analytics}, ${space.name}, #{ui.your.events.here}, #{ui.workspace.settings}, #{ui.members}, #{ui.invite.a.member}, #{ui.transfer.workspace.ownership}, #{ui.pending.ownership.transfer} |
| workspace\history-versions.html | 0 | 0 | #{family.versions}, ${v.occasion} |
| workspace\history.html | 11 | 2 | #{ui.private.family.history}, #{ui.gift.history}, #{ui.correct.or.archive}, #{sweep.contacts}, #{ui.add.a.family.contact}, #{ui.record.a.gift}, #{ui.confirmed.incoming.gifts.from.linked.guests}, #{ui.link.an.event.guest}, #{ui.export.family.records}, #{ui.import.a.family.book}, #{ui.contact.numbers}, #{ui.upcoming.ceremony.reminder}, #{ui.link.duplicate.contacts}, #{family.alias.history} |
| workspace\index.html | 2 | 0 | #{ui.workspaces}, #{ui.your.invitations}, #{ui.create.workspace} |
| workspace\invoice.html | 1 | 0 | #{format.invoice.inv(${#strings.toString(invoice.id)})}, /${invoice.code} · ${invoice.period}/ |
| workspace\quote.html | 2 | 0 | #{format.plan(${#strings.toString(quote.code)})}, #{entitlement.options} |
| workspace\roles.html | 1 | 1 | #{roles.workspace} |

## Controller route inventory

Existing route declarations below are read from the actual controllers. No new destination is invented.

### AdminController

- `"/admin")`
- `"/users/create")`
- `"/support") public String support(Principal p,Model m,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="1") int page) {`
- `"/settings") public String settings(Principal p,Model m) {`
- `"/settings/maintenance")`
- `"/settings/maintenance/{id}/cancel")`
- `"/settings") public String setting(Principal p,@RequestParam String key,@RequestParam(defaultValue="") String value,`
- `"/health") public String health(Principal p,Model m) {`
- `"/support/{id}") public String ticket(@PathVariable long id,Principal p,Model m) {`
- `"/support/{id}") public String triage(@PathVariable long id,@RequestParam String status,@RequestParam String note,`
- `"/content") public String content(Principal p,Model m) { m.addAttribute("docs",platform.documents(access.id(p))); return "admin/content"; }`
- `"/content") public String draft(Principal p,@RequestParam String page,@RequestParam String locale,@RequestParam String title,@RequestParam String body) {`
- `"/content/{id}/publish") public String publish(@PathVariable long id,Principal p) {`
- `"/plans") public String plans(Principal p,Model m,@RequestParam(required=false) Long edit) {`
- `"/plans") public String plan(Principal p,@RequestParam String code,@RequestParam String price,@RequestParam String currency,`
- `"/plans/{id}/publish") public String publishPlan(Principal p,@PathVariable long id,@RequestParam(defaultValue="false") boolean retire) {`
- `"/directory") public String directory(Principal p,Model m,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page) {`
- `"/users/{id}/name")`
- `"/users/{id}/status")`
- `"/audit")`
- `"/users/bulk/preview")`
- `"/users/bulk/apply")`
- `"/users/export/{format}")`
- `"/audit/export/{format}")`
- `"/users/{id:\\d+}")`
- `"/users/{id}/profile")`
- `"/users/{id}/invitation/revoke")`
- `"/users/{id}/role")`
- `"/users/{id}/grants")`

### AnalyticsController

- `"/events/{event}/analytics")`

### AuditEvidenceController

- `{"/events/{event}/audit/entries/{id}","/admin/audit/entries/{id}"})`
- `{"/events/{event}/audit/anomalies","/admin/audit/anomalies"})`

### BankQrController

- `"/events/{event}/bank/qr")`
- `"/events/{event}/bank/qr") public String upload(@PathVariable long event,@RequestParam long account,@RequestParam MultipartFile file,Principal p) throws IOException{`
- `"/events/{event}/bank/qr/{id}/review") public String review(@PathVariable long event,@PathVariable UUID id,@RequestParam boolean approve,`
- `"/events/{event}/bank/qr/{id}/publish") public String publish(@PathVariable long event,@PathVariable UUID id,@RequestParam(defaultValue="false") boolean consent,Principal p){`
- `"/events/{event}/bank/qr/withdraw") public String withdraw(@PathVariable long event,Principal p){qr.withdraw(event,access.id(p));return "redirect:/events/"+event+"/bank/qr";}`
- `"/events/{event}/bank/qr/{id}/image") public ResponseEntity<byte[]> image(@PathVariable long event,@PathVariable UUID id,Principal p){return response(qr.image(event,access.id(p),id));}`
- `"/invite/{token}/payment-qr") public ResponseEntity<byte[]> guest(@PathVariable String token){`

### BillingController

- `"/workspaces/{space}/billing")`
- `"/workspaces/{space}/billing/preview")`
- `"/workspaces/{space}/billing/subscribe")`
- `"/workspaces/{space}/billing/trial")`
- `"/workspaces/{space}/billing/schedule")`
- `"/workspaces/{space}/billing/scheduled/{id}/withdraw")`
- `"/workspaces/{space}/billing/invoices/{id}")`
- `"/workspaces/{space}/billing/invoices/{id}/pdf")`
- `"/workspaces/{space}/billing/cancel")`
- `"/admin/billing")`
- `"/admin/billing/{invoice}/verify")`
- `"/admin/billing/refunds")`
- `"/admin/billing/promotions")`

### BrandingController

- `"/images/platform-logo")`
- `"/admin/settings/logo")`
- `"/admin/settings/logo/reset")`

### CashHistoryController

- `"/events/{event}/cash/history")`
- `"/workbook") public ResponseEntity<byte[]> workbook(@PathVariable long event,@ModelAttribute CashHistoryService.Filter filter,Principal principal) throws IOException{`
- `"/handover/{id}") public String receipt(@PathVariable long event,@PathVariable long id,Principal principal,Model model){`

### CeremonyController

- `"/calendar")`
- `"/admin/ceremony-types")`
- `"/admin/ceremony-types/groups")`
- `"/admin/ceremony-types/template")`
- `"/admin/ceremony-types/fields")`
- `"/events/{event}/setup/fields")`
- `"/admin/ceremony-types")`
- `"/events/{event}/setup")`
- `"/events/{event}/setup/settings")`
- `"/events/{event}/setup/profile")`
- `"/events/{event}/setup/schedule")`
- `"/events/{event}/setup/schedule/remove")`

### ChamnongdaiController

- `"/events/{event}/chamnongdai")`
- `"/declarations/{id}/reject")`
- `"/quick")`

### DashboardController

- `"/dashboard")`
- `"/events/new")`
- `"/events")`
- `"/events/{id}/duplicate")`
- `"/profile")`
- `"/profile/password")`
- `{"/profile","/account/security"}) public String profile(Principal p,Model model){`
- `"/profile/email")`
- `"/profile/close")`
- `"/profile/avatar")`
- `value="/profile/avatar",produces="image/png")`
- `"/profile/avatar/remove")`
- `"/profile/preferences")`
- `"/profile/presentation")`
- `"/profile/sessions/{key}/revoke")`

### DecisionPolicyController

- `"/events/{event}/approvals/policies")`

### EventAuditController

- `"/events/{event}/audit")`
- `"/workbook")`

### EventController

- `"/events/{event}")`
- `"/readiness/tasks")`
- `"/readiness")`
- `"/edit") public String edit(@PathVariable long event,@RequestParam String name,@RequestParam(defaultValue="") String bride,@RequestParam(defaultValue="") String groom,@RequestParam String venue,@RequestParam LocalDate date,@RequestParam String fx,@RequestParam(required=false) String auditReason,Principal p,RedirectAttributes f){return action(event,"",f,()->weddings.edit(event,uid(p),name,bride,groom,venue,date,fx,auditReason));}`
- `"/status") public String status(@PathVariable long event,@RequestParam String next,@RequestParam(required=false) String reason,Principal p,RedirectAttributes f){return action(event,"",f,()->weddings.transition(event,uid(p),next,reason));}`
- `"/guests")`
- `"/guests/save") public String guest(@PathVariable long event,@RequestParam(required=false) Long id,@RequestParam String name,@RequestParam(defaultValue="") String phone,@RequestParam String side,@RequestParam(required=false) Long group,@RequestParam int invited,@RequestParam(defaultValue="false") boolean duplicate,@RequestParam(required=false) String duplicateReason,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.guest(event,uid(p),id,name,phone,side,group,invited,duplicate,duplicateReason));}`
- `"/guests/check-in") public String checkin(@PathVariable long event,@RequestParam long guest,@RequestParam int actual,@RequestParam(required=false) Long version,@RequestParam(required=false) String reason,@RequestParam(required=false) UUID key,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.attendance(event,uid(p),guest,actual,version,reason,key));}`
- `"/guests/{guest}/archive")`
- `"/guests/import") public String importGuests(@PathVariable long event,@RequestParam String content,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.importGuests(event,uid(p),content));}`
- `"/groups") public String group(@PathVariable long event,@RequestParam String name,Principal p,RedirectAttributes f){return action(event,"/guests",f,()->weddings.group(event,uid(p),name));}`
- `"/stations/manage")`
- `"/stations/save")`
- `"/rates")`
- `"/rates")`
- `"/rates/{rate}/cancel")`
- `"/team")`
- `"/team/ownership")`
- `"/ownership/{transfer}")`
- `"/team/add") public String member(@PathVariable long event,@RequestParam String email,@RequestParam String role,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.member(event,uid(p),email,role));}`
- `"/team/{user}/role")`
- `"/team/remove") public String remove(@PathVariable long event,@RequestParam long user,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.removeMember(event,uid(p),user));}`
- `"/stations") public String station(@PathVariable long event,@RequestParam String name,Principal p,RedirectAttributes f){return action(event,"/team",f,()->weddings.station(event,uid(p),name));}`
- `"/guests/{id}/delete")`
- `"/groups/{id}/rename")`
- `"/groups/{id}/delete")`
- `"/stations/{id}/rename")`
- `"/stations/{id}/delete")`
- `"/gifts")`
- `"/gifts/{gift}") public String gift(@PathVariable long event,@PathVariable long gift,Principal p,Model m){String role=init(event,p,m);long user=uid(p);giftAccess(event,user);var g=giftBook.gift(event, gift);if(role.equals("CASHIER")&&((Number)g.get("created_by")).longValue()!=user)throw new org.springframework.security.access.AccessDeniedException("Own gift only");m.addAttribute("gift",g);m.addAttribute("identityKey",UUID.randomUUID());m.addAttribute("identityHistory",db.rows("SELECT * FROM gift_identity_request WHERE event_id=? AND gift_id=? ORDER BY id DESC",event,gift));m.addAttribute("transferAccounts",db.rows("SELECT id,bank_name,currency,account_suffix FROM receiving_account WHERE event_id=? AND verified_by IS NOT NULL AND active ORDER BY bank_name,id",event));m.addAttribute("adjustmentKey",UUID.randomUUID());m.addAttribute("payments",db.rows("SELECT p.*,old.source_id,newer.new_id AS replacement_id,u.display_name AS reviewer,p.decided_at AT TIME ZONE 'Asia/Phnom_Penh' AS decision_local,t.net,t.gift_version,t.posting FROM payment p JOIN adjustment_target t ON t.payment_id=p.id LEFT JOIN payment_replacement old ON old.new_id=p.id LEFT JOIN payment_replacement newer ON newer.source_id=p.id LEFT JOIN app_user u ON u.id=p.verified_by WHERE p.event_id=? AND p.gift_id=? ORDER BY p.id",event,gift));m.addAttribute("items",db.rows("SELECT * FROM gift_item WHERE event_id=? AND gift_id=?",event,gift));m.addAttribute("ledger",db.rows("SELECT l.*,u.display_name AS actor,l.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS posted_local FROM ledger_entry l JOIN payment p ON p.id=l.payment_id LEFT JOIN app_user u ON u.id=l.posted_by WHERE p.gift_id=? AND l.event_id=? ORDER BY l.id",gift,event));m.addAttribute("receipts",db.rows("SELECT version,issued_at FROM gift_receipt WHERE event_id=? AND gift_id=? ORDER BY version DESC",event,gift));m.addAttribute("adjustments", db.rows("""`
- `"/payments/verify")`
- `"/payments/{payment}/replace")`
- `"/adjustments/request")`
- `"/adjustments/revise")`
- `"/adjustments/review") public String review(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,@RequestParam(defaultValue="") String reason,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewAdjustment(event,uid(p),id,approve,reason));}`
- `"/cash") public String cash(@PathVariable long event,Principal p,Model m){String role=init(event,p,m);long user=uid(p);access.require(event,user,OPERATE);m.addAttribute("stations",db.rows("SELECT * FROM station WHERE event_id=? AND enabled ORDER BY name",event));m.addAttribute("shifts",db.rows("SELECT s.*,detail.recount_requested,detail.closing_custodian,detail.opening_source,provider.display_name AS opening_from_name,detail.station_code_at_open,EXISTS(SELECT 1 FROM shift_recovery r WHERE r.shift_id=s.id AND r.status='PENDING') AS recovery_pending,coalesce(detail.station_name_at_open,st.name) AS station_name,u.display_name FROM cashier_shift_balance s JOIN cashier_shift detail ON detail.id=s.id LEFT JOIN app_user provider ON provider.id=detail.opening_from JOIN station st ON st.id=s.station_id JOIN app_user u ON u.id=s.user_id WHERE s.event_id=? AND (?=false OR s.user_id=?) ORDER BY s.id DESC",event,role.equals("CASHIER"),user));m.addAttribute("usdNotes",BanknoteCount.USD);`
- `"/cash/open") public String open(@PathVariable long event,@RequestParam long station,@RequestParam String usd,@RequestParam String khr,@RequestParam(required=false) String openingSource,@RequestParam(required=false) Long suppliedBy,Principal p,RedirectAttributes f){return action(event,"/cash",f,()->finance.open(event,uid(p),station,usd,khr,openingSource,suppliedBy));}`
- `"/cash/close") public String close(@PathVariable long event,@RequestParam String usd,@RequestParam String khr,@RequestParam(defaultValue="") String reason,@RequestParam(required=false) Long holder,@RequestParam(required=false) String destination,Principal p,RedirectAttributes f){return action(event,"/cash",f,()->finance.close(event,uid(p),usd,khr,reason,holder,destination));}`
- `"/cash/count-notes")`
- `"/cash/counts/{count}/receive")`
- `"/cash/counts/{count}/retain")`
- `"/cash/recovery")`
- `"/cash/recovery/review")`
- `"/identity/request")`
- `"/identity/review")`
- `"/adjustments/cancel")`
- `"/adjustments/flag")`
- `"/adjustments/resolve")`
- `"/amendments/request")`
- `"/amendments/review")`
- `"/cash/handover")`
- `"/cash/accounts")`
- `"/cash/handover/cancel")`
- `"/cash/handover/acknowledge")`
- `"/cash/handover/review") public String reviewHandover(@PathVariable long event,@RequestParam long id,@RequestParam boolean approve,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewHandover(event,uid(p),id,approve));}`
- `"/cash/variance/review") public String reviewShift(@PathVariable long event,@RequestParam long id,@RequestParam(required=false) Long count,@RequestParam(defaultValue="true") boolean approve,@RequestParam(defaultValue="") String reason,Principal p,RedirectAttributes f){return action(event,"/approvals",f,()->finance.reviewShiftCount(event,uid(p),id,count,approve,reason));}`
- `"/approvals") public String approvals(@PathVariable long event,Principal p,Model m){init(event,p,m);access.require(event,uid(p),"OWNER","MANAGER","FINANCE");m.addAttribute("legacyAccounts",db.rows("SELECT id,bank_name,account_suffix,currency FROM receiving_account WHERE event_id=? AND verified_by IS NOT NULL ORDER BY bank_name,id",event));m.addAttribute("pending",db.rows("SELECT p.*,g.giver_name,g.created_by FROM payment p JOIN gift g ON g.id=p.gift_id WHERE p.event_id=? AND p.status='PENDING' ORDER BY p.id",event));m.addAttribute("adjustments",db.rows("SELECT a.*,p.currency,g.giver_name FROM adjustment a JOIN payment p ON p.id=a.payment_id JOIN gift g ON g.id=p.gift_id WHERE a.event_id=? AND a.status='PENDING' AND a.prior_report_id IS NULL",event));m.addAttribute("authorized",db.rows("SELECT a.id,p.gift_id,p.currency,a.delta FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.event_id=? AND a.status='AUTHORIZED'",event));m.addAttribute("handovers",db.rows("SELECT * FROM handover WHERE event_id=? AND status='PENDING'",event));m.addAttribute("identities",db.rows("SELECT r.*,g.guest_id AS current_guest,c.name AS current_guest_name,t.name AS target_name,g.giver_name AS current_giver,g.side AS current_side,g.group_label AS current_group FROM gift_identity_request r JOIN effective_gift g ON g.id=r.gift_id AND g.event_id=r.event_id JOIN guest c ON c.id=g.guest_id AND c.event_id=r.event_id LEFT JOIN guest t ON t.id=r.target_guest AND t.event_id=r.event_id WHERE r.event_id=? AND r.status='PENDING' ORDER BY r.id DESC",event));m.addAttribute("inquiries",db.rows("SELECT f.*,p.currency,a.delta,p.gift_id FROM refund_inquiry f JOIN adjustment a ON a.id=f.adjustment_id JOIN payment p ON p.id=a.payment_id WHERE f.event_id=? AND f.outcome IS NULL ORDER BY f.id",event));m.addAttribute("recoveries",db.rows("SELECT r.*,s.user_id FROM shift_recovery r JOIN cashier_shift s ON s.id=r.shift_id WHERE r.event_id=? AND r.status='PENDING' ORDER BY r.id",event));m.addAttribute("variances",db.rows("SELECT s.*,u.display_name,(SELECT max(c.id) FROM shift_count c WHERE c.shift_id=s.id) AS count_id FROM cashier_shift s JOIN app_user u ON u.id=s.user_id WHERE s.event_id=? AND s.status='REVIEW' AND NOT s.recount_requested AND NOT EXISTS(SELECT 1 FROM shift_recovery r WHERE r.shift_id=s.id AND r.status='PENDING')",event));return "event/approvals";}`
- `"/gifts/{gift}/receipts/{version}")`
- `"/gifts/{gift}/receipts/{version}/download")`
- `"/adjustments/execute")`
- `"/reports/review")`
- `"/bank/reconciliation.xlsx")`
- `"/bank")`
- `"/bank/accounts")`
- `"/bank/accounts/{id}/verify")`
- `"/bank/accounts/{id}/disable")`
- `"/bank/statement")`
- `{"/payments","/ledger"})`
- `"/reports")`
- `"/reports/csv")`
- `"/reports/xlsx")`
- `"/reports/pdf")`

### EventRoleController

- `"/events/{event}/roles")`
- `"/copy")`
- `"/assign")`
- `"/deactivate")`

### ExportJobController

- `"/events/{event}/reports/exports")`
- `"/{key}")`

### FamilyHistoryController

- `"/workspaces/{id}/history")`
- `"/contacts")`
- `"/entries")`
- `"/contacts/link")`
- `"/reminders")`
- `"/import")`
- `"/export")`
- `"/link")`
- `"/correct")`
- `"/entries/{key}/revise")`
- `"/entries/{key}/versions")`
- `"/archive")`

### GiftCaptureController

- `"/events/{event}")`
- `"/record")`
- `"/record/guest")`
- `"/record")`

### GuestIntakeController

- `"/give/{token}")`
- `"/give/{token}")`
- `"/give/{token}/language")`
- `"/events/{event}/qr")`
- `"/events/{event}/qr/issue")`
- `"/events/{event}/qr/revoke")`

### GuestOperationsController

- `"/events/{event}")`
- `"/attendance")`
- `"/attendance/export")`
- `"/attendance/walk-in")`
- `"/attendance/scan")`
- `"/guests/{guest:[0-9]+}")`
- `"/guests/{guest}/details")`
- `"/guests/groups/preview")`
- `"/groups/preview")`
- `"/guests/groups/commit")`
- `{"/groups","/relationships"})`
- `"/relationships")`
- `"/groups/defaults")`
- `"/groups/{id}/settings")`
- `{"/invitations","/rsvp"})`
- `"/invitations/draft")`
- `"/invitations/publish")`
- `"/invitations/payment-instructions")`
- `"/invitations/payment-instructions/withdraw")`
- `"/invitations/unpublish")`
- `"/invitations/{guest}/share")`
- `"/invitations/{guest}/telegram")`
- `"/invitations/{guest}/consent")`
- `"/invitations/{guest}/send")`
- `"/invitations/{guest}/revoke")`
- `"/rsvp/{guest}/update")`
- `{"/seating","/tables"})`
- `"/seating/print")`
- `"/seating/export.xlsx")`
- `"/seating/export")`
- `"/tables")`
- `"/tables/{table}/remove")`
- `"/seating/assign")`
- `"/guests/import")`
- `"/guests/import/preview")`
- `"/guests/import/commit")`
- `"/guests/import/template")`
- `"/guests/import/{job}/errors")`
- `{"/guests/import/template.xlsx","/guests/export.xlsx"})`
- `"/guests/export")`

### GuestPaymentController

- `"/give/{token}/pay")`
- `"/give/{token}/pay/{payment}")`

### InvitationController

- `"/invite/{token}")`
- `"/language")`
- `"/media/{image}")`
- `"/received")`
- `"/unsubscribe")`
- `"/rsvp")`

### ItemController

- `"/events/{event}/items")`
- `"/custody")`
- `"/custody")`
- `"/custody/{id}")`
- `"/categories")`

### MemoryController

- `"/events/{event}/memories")`
- `"/{id}/caption")`
- `"/{id}/remove")`
- `"/{id}/media")`

### NoticeSettingsController

- `"/notifications/preferences")`
- `"/notifications/preferences")`
- `"/admin/notification-deliveries")`
- `"/admin/notification-deliveries/retry")`

### NotificationController

- `"/notifications")`
- `"/channels")`
- `"/channels/{id}/revoke")`
- `"/{id}")`

### OperationsReportController

- `"/events/{event}/reports/catalog")`
- `"/workbook")`

### PaperIntakeController

- `"/events/{event}/paper-intake")`
- `"/{id}/review")`
- `"/{id}/post")`

### PaymentController

- `"/payments/callback/{provider}")`
- `"/events/{event}/payments")`
- `"/events/{event}/payments/{provider}")`

### PhoneChangeController

- `"/account/phone")`
- `"/request")`
- `"/confirm")`

### PlanningController

- `"/events/{event}")`
- `"/planning")`
- `"/tasks")`
- `"/tasks/milestones/{id}/schedule")`
- `"/tasks/milestones/{id}/complete")`
- `"/planning/vendors")`
- `"/planning/category")`
- `"/planning/policy")`
- `"/planning/vendors/reuse")`
- `"/planning/quotes/{quote}/expense")`
- `"/planning/quotes/{quote}/contract")`
- `"/planning/quotes/{quote}/deliverables")`
- `"/planning/budgets")`
- `"/planning/expenses")`
- `"/planning/budget-workbook")`
- `"/planning/expenses")`
- `"/planning/export")`
- `"/planning/expenses/state")`
- `"/planning/returns")`
- `"/planning/payments")`
- `"/tasks")`
- `"/planning/quotes")`
- `"/planning/quotes/select")`
- `"/planning/quotes/accept")`
- `"/tasks/milestones")`
- `"/tasks/comment")`
- `"/planning/review")`
- `"/planning/review-policy")`
- `"/planning/review-withdrawal")`
- `"/tasks/{task}/edit")`
- `"/tasks/{task}/archive")`
- `"/tasks/{task}/checklist")`
- `"/tasks/milestones/{id}")`
- `"/tasks/status")`

### PrivateImageController

- `"/events/{event}/files")`
- `"/{kind}/{target}")`
- `"/{kind}/{target}")`
- `"/{kind}/{target}/remove")`
- `"/image/{id}")`

### ProfileRetentionController

- `"/admin/settings/retention")`
- `"/{id}")`

### PublicController

- `"/") public String home(Model model,Locale locale) {`
- `{"/about","/privacy-policy","/terms","/help","/features","/faq"})`
- `"/pricing") public String pricing(Model model) {`
- `value="/sitemap.xml",produces="application/xml")`
- `"/contact") public String contact() { return "public/contact"; }`
- `"/contact") public String contact(@RequestParam String name,@RequestParam String email,@RequestParam String subject,`
- `"/language") public String language(@RequestParam String locale,@RequestParam(defaultValue="/") String page,`
- `"/login") public String login() { return "auth/login"; }`
- `"/register") public String register(Model model,Locale locale) {`
- `"/register")`
- `{"/forgot-password","/resend-verification","/verify-email","/reset-password"})`
- `{"/forgot-password","/resend-verification"})`
- `{"/verify-email","/reset-password"})`

### ReceiptShareController

- `"/events/{event}/gifts/{gift}/share")`
- `"/events/{event}/gifts/{gift}/share/revoke")`
- `"/shared-receipt")`
- `"/shared-receipt")`

### ReviewInboxController

- `"/reviews/{event}/{type}/{id}")`
- `"/reviews/{event}/{type}/{id}/changes")`
- `"/reviews/{event}/{type}/{id}/revise-planning")`
- `"/reviews/{event}/FINALIZATION/{id}/revise-final")`
- `"/reviews/{event}/PAPER/{id}/revise-paper")`
- `"/reviews/{event}/{type}/{id}/resubmit")`
- `"/reviews")`

### RoleDirectoryController

- `"/admin/roles")`
- `"/admin/permissions")`
- `"/workspaces/{id}/roles")`
- `"/events/{event}/team/roles")`

### ScopedSettingsController

- `{"/admin/settings/preferences","/workspaces/{workspace}/settings","/events/{event}/settings","/profile/settings"})`
- `{"/admin/settings/preferences","/workspaces/{workspace}/settings","/events/{event}/settings","/profile/settings"})`
- `"/admin/master-data")`
- `"/admin/master-data")`
- `"/events/{event}/settings/presets")`
- `"/events/{event}/settings/financial")`

### SecondFactorController

- `"/account/mfa")`
- `"/begin") public String begin(@RequestParam String password,Principal principal,HttpSession session,RedirectAttributes flash) {`
- `"/enroll") public String enroll(Principal principal,HttpSession session,@RequestParam String code,RedirectAttributes flash) {`
- `"/challenge") public String challenge(Principal principal,HttpSession session,@RequestParam String code,RedirectAttributes flash) {`

### ShiftReceiptController

- `"/events/{event}/cash/shifts")`
- `"/{shift}/receipts")`

### StaffInvitationController

- `"/events/{event}/team/invite")`
- `"/events/{event}/team/invitations/revoke")`
- `"/staff-invitations/respond")`

### WorkspaceController

- `"/workspaces")`
- `"/{id}")`
- `"/{id}/profile")`
- `"/{id}/branding")`
- `"/{id}/logo")`
- `"/{id}/invite")`
- `"/{id}/invitations/{invite}/reissue")`
- `"/invitations/{invite}")`
- `"/{id}/revoke")`
- `"/{id}/member")`
- `"/{id}/transfer")`
- `"/{id}/transfer/decide")`
- `"/{id}/archive")`

## Shared assets and translations

- English and Khmer resource bundles read as UTF-8; existing keys reused wherever possible.
- Local Public Sans and Battambang fonts support both scripts.
- All CSS and JavaScript assets inspected for navigation, responsive rules, form submit handlers and media workflows.
- Existing landing illustration provenance: static/images/landing/ASSET-NOTES.md.

## Acceptance limitations

Static rendering and fixture browser checks cannot certify live database workflows, actual bank callbacks or production performance. Report these separately; never simulate payment success.
