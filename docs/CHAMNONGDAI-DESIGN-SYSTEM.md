# ChamNongDai product design system

Implementation: `src/main/resources/static/css/product-system.css`, loaded last by both application and authentication shells. Existing MVC routes, native forms and server-side permissions remain authoritative.

## Foundations

| Token | Default | Use |
|---|---|---|
| `--rose` | `#7b243d` | Primary actions and navigation |
| `--rose-dark` | `#58182c` | Hover and strong emphasis |
| `--gold` | `#b28b51` | Borders and decorative emphasis; not small body text |
| `--bg` | `#f8f5f0` | Warm page background |
| `--surface` | `#ffffff` | Forms, cards and data surfaces |
| `--ink` | `#29272b` | Body text |
| `--muted` | `#6b6267` | Secondary text |
| `--line` | `#e6ded8` | Surface boundaries |
| `--ok` | `#24734f` | Successful states |
| `--danger` | `#b12c38` | Errors and destructive controls |

Operator-selected palettes continue to work. The default palette explicitly overrides older body-level tokens. Success, pending and error states always include their translated text; color alone is insufficient.

- Typography: locally bundled Public Sans and Battambang, system sans-serif fallback. Fluid page headings, 1.15rem section headings, .875rem control labels, .75rem secondary labels. Khmer headings and labels retain normal letter spacing and increased line height.
- Spacing scale: 4, 8, 12, 16, 24, 32 and 48px; fluid page padding from 16 to 40px.
- Radii: 8px controls, 12px nested cards, 16px panels, 24px hero surfaces.
- Shadows: one restrained surface shadow; hover states primarily use borders and background changes.
- Icons: local Lucide SVG paths on a 24px grid, usually displayed at 20px. Decorative icons are hidden from assistive technology. The SVG fragment has a matching upstream license and pinned source revision under `static/vendor/lucide`.

## Reusable components

| Component | Contract |
|---|---|
| `.dash-card` | Direct destination, icon, translated title and short description; optional server-side permission condition |
| `feature-directory :: directory` | Uses the existing event context (`event`, role and permission booleans); reused on both dashboard levels |
| `.metric` | Actual model value and visible label; never a decorative statistic |
| `.status[data-state]` | Translated status text plus success/pending/error colors |
| `.btn-primary` | Main action; `.btn-outline-primary` secondary; danger variant only for destructive actions |
| `.form-control`, `.form-select`, `.field` | Native validation, visible label, 44px input height and keyboard focus |
| `.table-responsive` | Contained horizontal scrolling, keyboard focus and accessible region name; page itself must not overflow |
| `.section-jumps` | Direct links to existing section anchors, without hiding the underlying forms |
| `progress` | Native accessible meter with explicit label and actual numerator/denominator; visible numeric values remain available |
| `.task-board`, `.task-column`, `.task-card` | Status columns without drag-and-drop; native status and assignment forms remain keyboard accessible |
| `.budget-category` | Actual allocation, paid amount, available commitment and utilization, with currency kept separate |
| `.seating-table` | Actual capacity and occupied seats, plus existing accessible assignment forms |
| `.contact-card` | Authorized family contact, existing name and direct gift-history filter |
| Existing media dialog/upload | Retains authorized source URLs, caption, type filters, progress, errors and native file selection; caption search filters only already-rendered authorized media |

Existing empty states, confirmation dialogs and form submission/loading handlers are retained. No frontend-only mutation or optimistic financial success state is introduced.

## Responsive and accessible behavior

- Below 600px: one-column feature directory and task board, two-column compact metrics, full-width primary page actions, comfortable touch controls.
- At 600–850px: two-column dashboard features where space allows; mobile navigation drawer.
- Above 850px: flat desktop sidebar, optionally collapsed to 76px; collapsed links retain accessible names and tooltips.
- Above 1200px: four task status columns; guest composer and directory appear together.
- Mobile drawer: Escape closes it, Tab remains inside, background content becomes inert while open, and focus returns to the toggle. Native navigation stays available when JavaScript is disabled.
- Motion: short surface transitions only; disabled for both operating-system and saved reduced-motion preferences.
- Existing high-contrast and large-text preferences remain available. This is an implementation specification, not a claim of independently audited WCAG conformance.

## Data and security boundaries

Dashboard guest aggregates are queried only for the already-authorized, paginated wedding IDs. Financial read cards use actual grants; ceremony flags suppress unavailable invitation and seating features. Workspace history follows the existing family-history permission. Customer and platform layouts remain distinct. Payment-provider availability, confirmations, financial approvals, CSRF tokens and private media access continue to be enforced by the existing application.
