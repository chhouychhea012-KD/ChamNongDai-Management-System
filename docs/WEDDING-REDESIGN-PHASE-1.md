# Visual wedding companion — Phase 1

The public home page now introduces ChamNongDai through a wedding illustration, family scenarios, four setup steps, eight simplified screen previews, and a private memories showcase. It replaces the previous repeated text-card sections with shorter copy and visual hierarchy. The FAQ uses native accessible disclosure controls.

## Source findings and scope

Before implementation, the source inventory contained 113 Thymeleaf templates, 8 CSS files, 3 JavaScript files, 40 controllers, 79 services, the JDBC `Store`, and 100 SQL migrations declaring 143 application tables. The database/UI mapping, ERD, route map, permission matrix, and UI/UX audit were cross-checked against the relevant controllers, security configuration, templates, and memory services. Older documentation contains earlier counts and describes memories as a proposed extension; V129 and the current controller/service already implement it.

This phase changes public presentation only. The only controller change sets `publicLanding=true` on the home model so the shared layout loads the new stylesheet and decorative script only on `/`. Registration, login, wedding creation, dashboards, and the private gallery remain the existing workflows, for subsequent design phases. Existing local changes to guest pages, shared ceremony CSS, Maven configuration, application-dev properties, and translation keys were preserved.

## Files and integration

| File | Change |
|---|---|
| `templates/public/home.html` | Wedding hero, family scenarios, steps, eight feature previews, memory preview, FAQ, CTAs |
| `static/css/wedding-home.css` | Scoped ivory/burgundy/gold tokens, responsive grids, typography, image framing, focus states, motion preferences |
| `static/js/wedding-home.js` | Small optional entrance effects; content never starts hidden |
| `templates/fragments/wedding-icon.html` | Reusable original SVG line icons |
| `templates/fragments/layout.html` | Conditional home-only CSS and script |
| `controller/PublicController.java` | Home-only presentation flag |
| `messages.properties`, `messages_km.properties` | 128 synchronized `wedding.home.*` keys per language |
| `static/images/landing/cambodian-wedding-scenes.png` | Original four-scene illustrative asset; provenance and exact prompt in adjacent `ASSET-NOTES.md` |
| `UiPresentationTest.java`, `ui_presentation.mjs` | Existing rendering/browser checks extended for the new design |

Anonymous primary CTAs use `/register`. Signed-in primary CTAs use `/dashboard`, allowing users to choose their existing wedding. Existing first-wedding creation uses `/events/new`, submitted to `POST /events`. The public page does not guess an event ID or link directly into a private album.

Product previews are expressly labeled simplified illustrations of existing features, not screenshots or interactive controls. They show real field concepts without fictional customer identities, invented financial totals, testimonials, or usage counts. The memory preview explicitly identifies the sample video tile as non-playable.

## Memory boundaries verified in source

`MemoryController` and `MemoryService` require the current event owner for listing, upload, media reads, captions, and removal. Actual media is served through authenticated `/events/{event}/memories/{id}/media`, with `no-store`. `MemoryStorage` keeps blobs outside static resources, validates supported media and size, and rejects unsafe filenames. Uploads use the existing event-state and quota checks. JPEG/PNG photos and supported MP4/WebM videos are implemented; the existing UI already includes upload progress, filtering, a lightbox, captions, and versioned removal.

`private_image` and `private_image_purge` serve separate private evidence/retention workflows. The landing page does not repurpose them or broaden access. Existing applied migrations, `.env`, ownership checks, CSRF processing, financial calculations, and private storage were not changed.

## Local review

Start the application using your normal existing database configuration, then open `http://localhost:8090/` (or your configured port).

1. Check English and Khmer using the existing language button. Review Khmer phrasing with a fluent speaker before release.
2. At 375, 768, and 1440 CSS pixels, check the hero, family cards, previews, gallery sample, navigation, and FAQ. Confirm there is no horizontal scrolling.
3. Signed out, verify primary CTAs open registration. Signed in, verify they open your dashboard. Follow the existing New wedding flow; no registration or wedding-creation workflow was replaced in this phase.
4. Open an owned wedding and its existing Memories page. Confirm real uploads, viewing, caption editing, and removal using supported files and an editable wedding status. Confirm a different owner cannot access the album. Database-backed workflow tests require a separate disposable database.
5. Use the keyboard to reach every link and FAQ. Test the mobile menu and Escape key. Disable JavaScript: public content, links, and native FAQ disclosures should remain usable.
6. Enable reduced motion and check that entrance effects and smooth scrolling stop. Review larger text and high contrast settings when signed in.

## Verification evidence

- Maven: `UiPresentationTest`, `LocaleCoverageTest`, and `MemoryStorageTest`: **12 tests passed, zero failures or errors**. Real Thymeleaf rendering covers both languages, authenticated and anonymous home CTAs, CSRF form output, asset inclusion, and the absence of home-only CSS from the dashboard.
- Template contract: **114 templates, 172 fragment inclusions, 284 forms, and 633 route/asset references checked**. No unresolved route or fragment references.
- Headless Chrome: **27 page/viewport combinations** at **375, 768, and 1440 pixels**, including English/Khmer home, authenticated home, login, and dashboard regression fixtures. Checks cover overflow, loaded CSS, missing translations, JavaScript errors, mobile navigation, CTA destinations, FAQ disclosures, section anchors, public/private media separation, no-JavaScript fallback, and reduced motion.
- Screenshots and machine-readable results: `target/ui-review/home-en-1440.png`, `home-en-375.png`, `home-km-375.png`, other page/viewport PNGs, and `browser-results.json`. Desktop English and mobile Khmer screenshots were visually inspected; a memory-gallery image crop was corrected and browser verification repeated.
- `node --check` passed for the new landing script and updated browser script. `git diff --check` passed for source and documentation changes.

Maven was run with the project's explicit cache path because the environment's default resolved to inaccessible `C:\.m2`. Missing dependencies were downloaded for testing. Resulting cache-only changes were restored; newly downloaded files were retained in ignored `target/maven-downloads`.

`RouteSecurityTest` and `MemoryMediaTest` were selected in the initial test attempt but **five database-dependent cases were skipped** because `RUN_DB_TESTS` was not enabled. Their authorization checks were inspected in source; they were not rerun against a live database. No application database was started, migrated, reset, or modified for this phase. Browser fixtures use synthetic test models and do not certify live registration, payments, private uploads, or database workflows.
