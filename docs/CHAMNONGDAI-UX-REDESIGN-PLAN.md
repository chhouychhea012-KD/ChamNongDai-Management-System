# ChamNongDai UX redesign plan

Status: Stage 1 (audit) done from reading templates, CSS and routes. Stage 2 started (design tokens only).
Nothing here has been checked in a browser. Earlier audits: `CHAMNONGDAI-UI-UX-AUDIT.md`, `UI-REDESIGN.md`.

## 1. What exists today
- 100+ Thymeleaf templates; CSS split across `app.css` (single minified rules), `dashboard-ui.css`, `ceremony-ui.css` (430 lines), `super-admin.css`, `give.css`, `footer.css`, `lang-switch.css`.
- Brand is already burgundy (`--rose`) and gold, with Public Sans + Battambang (Khmer) fonts bundled locally. The base is sound; the problems are consistency and navigation.
- Two navigation systems: an account-level sidebar (`fragments/sidebar.html`) and, inside a wedding, a row of tabs plus three `<details>` menus (`fragments/event-nav.html`).

## 2. Problems found
1. **Event navigation is a tab row with hidden dropdowns.** Operations, Planning and Reports sit inside `<details>` menus; Chamnongdai is one tab among many. Hard to scan on mobile.
2. **Sidebar is account-level only.** Inside a wedding it shows "My weddings / Create wedding / Calendar" and only two wedding links (added by us). Wedding modules are not in the sidebar.
3. **Sidebar icons are text glyphs** (`&#9638;`) reused for unrelated items, so they carry no meaning.
4. **Colours are scattered.** `ceremony-ui.css` and `app.css` hard-code many hex values (`#fffefa`, `#faf7f2`, `#fce9ef`…) next to the variables. Background was cool grey `#f8f7fa`, not ivory.
5. **Khmer readability.** Same line-height and size as English; Khmer needs more.
6. **Large pages:** `planning.html` (28 KB), `invitations.html` (21 KB), `cash.html` (20 KB), `gift-detail.html` (20 KB), `guests.html` (18 KB), `overview.html` (18 KB). Many forms and buttons on one page.
7. **Mobile:** only 2 media queries in `app.css`, 13 in `ceremony-ui.css`. Tables rely on `.table-responsive`.
8. **Feedback:** flash messages are shown per page; empty/loading states are not shared components.
9. **Super Admin** has its own sidebar (`admin-sidebar.html`) and CSS; it is already separated from workspace navigation.

## 3. Design system (decided)
| Item | Decision |
|---|---|
| Primary | Burgundy `#8a1f3d`, dark `#651630` |
| Accent | Champagne gold `#b8935a` |
| Page / surface | Ivory `#faf6ef` / white cards |
| Text | Charcoal `#2b2b2f`, secondary `#6b6a70` |
| Success / error | Green `#1f7a4d` / red `#b3261e` |
| Type | Public Sans + Battambang (already bundled); Khmer line-height 1.8, 16px |
| Focus | 3px gold outline; reduced-motion respected |
| Touch | 44px minimum control height under 768px |

Implemented in `static/css/theme.css` (loaded last, variables only).

## 4. Proposed event navigation (only existing routes)
- **Main:** Overview (`/events/{id}`)
- **Wedding management:** Guests, Attendance, Invitations, Setup/Team (OWNER, manage)
- **Chong Dai:** Chamnongdai & QR (`/chamnongdai`), Online payments (`/payments`, OWNER), Record gift, Gift book
- **Planning:** Budget & expenses, Tasks, Seating
- **Memories:** Ceremony memories (OWNER)
- **Operations / Reports:** Cash control, Approvals, Item custody, Reports, Analytics, Audit
Not linked because no route exists: Vendors as a separate module (inside planning), Settings page for workspace members beyond Team.

## 5. Page-by-page priority
1. Event sidebar grouping + real icons (replaces tab row on desktop, bottom/drawer on mobile).
2. Overview: wedding hero, countdown, guest/attendance/Chamnongdai cards, next tasks (real data only).
3. Chamnongdai workspace (QR + quick entry + records) — done in earlier work; add payment status column.
4. Guest QR page and payment pages — done; visual polish and 375/390px check.
5. Guests, attendance, invitations: split long pages into tabs.
6. Budget, tasks, memories (multi-file upload).
7. Super Admin: consistent cards/tables only.

## 6. Journey improvements
- Record Chamnongdai: Chamnongdai page → fill quick form → Save (already one page).
- Share QR: Chamnongdai page → Download/Print.
- Guest: scan → name, type, amount → pay or send → status.

## 7. Verification still required
Browser checks at 375/390/768/1024/1440px, Khmer rendering, keyboard navigation, print of QR cards.
