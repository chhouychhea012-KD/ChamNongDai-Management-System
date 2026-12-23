package com.assignment.chamnongdai.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.servlet.support.csrf.CsrfRequestDataValueProcessor;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafView;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import static org.junit.jupiter.api.Assertions.*;

/** Real Thymeleaf rendering with synthetic page models, without touching a database. */
class UiPresentationTest {
    @Test void bundledBootstrapMatchesTheIntegrityAttributeInBothLayouts() throws Exception {
        var resources = Path.of("src", "main", "resources");
        byte[] css = Files.readAllBytes(resources.resolve("static/vendor/bootstrap-5.3.3.min.css"));
        String digest = Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-384").digest(css));
        for (String shell : List.of("layout.html", "auth-layout.html")) {
            assertTrue(Files.readString(resources.resolve("templates/fragments/" + shell)).contains("integrity=\"sha384-" + digest + "\""), "Bootstrap is blocked by SRI in " + shell);
        }
    }

    private static class RenderView extends ThymeleafView {
        RenderView(String template, SpringTemplateEngine engine, Locale locale) {
            super(template);
            setTemplateEngine(engine);
            setLocale(locale);
        }
    }
    private Map<String,Object> base() {
        var model = new HashMap<String,Object>();
        model.put("siteSettings", Map.of("brand", "ChamNongDai", "logo", "", "palette", "original"));
        model.put("languagePage", "/");
        return model;
    }

    @SuppressWarnings("unchecked")
    private Map<String,Object> navigationFixture(Map<String,Object> model) {
        var events=(List<Map<String,Object>>)model.getOrDefault("events",List.of());
        var spaces=(List<Map<String,Object>>)model.getOrDefault("spaces",List.of());
        var selected=(Map<String,Object>)model.get("event");
        if (selected==null && !events.isEmpty()) selected=events.getFirst();
        var event=selected==null ? new HashMap<String,Object>() : new HashMap<>(selected);
        event.putIfAbsent("show_invitations",true); event.putIfAbsent("show_seating",true);
        String role=(String)model.getOrDefault("eventRole",event.getOrDefault("event_role","OWNER"));
        boolean hasEvent=selected!=null;
        var space=(Map<String,Object>)model.getOrDefault("space",spaces.isEmpty()?Map.of():spaces.getFirst());
        var nav=new HashMap<String,Object>();
        nav.put("event",event); nav.put("events",hasEvent?List.of(event):List.of()); nav.put("spaces",spaces); nav.put("space",space);
        nav.put("hasEvent",hasEvent); nav.put("hasSpace",!space.isEmpty()); nav.put("history",Boolean.TRUE.equals(space.get("history_allowed")));
        nav.put("owner",hasEvent && role.equals("OWNER")); nav.put("manage",hasEvent && Set.of("OWNER","MANAGER").contains(role));
        nav.put("finance",hasEvent && Set.of("OWNER","MANAGER","FINANCE").contains(role));
        nav.put("record",hasEvent && Set.of("OWNER","MANAGER","CASHIER").contains(role));
        nav.put("guests",hasEvent && !role.equals("FAMILY_MEMBER"));
        nav.put("attendance",hasEvent && Set.of("OWNER","MANAGER","CASHIER","RECEPTION").contains(role));
        nav.put("guestOps",hasEvent && Set.of("OWNER","MANAGER","RECEPTION").contains(role));
        nav.put("gifts",hasEvent && (Set.of("OWNER","MANAGER","FINANCE","CASHIER").contains(role) || Boolean.TRUE.equals(event.get("gift_read"))));
        nav.put("reports",hasEvent && (Set.of("OWNER","MANAGER","FINANCE").contains(role) || Boolean.TRUE.equals(event.get("report_read"))));
        nav.put("cashier",hasEvent && role.equals("CASHIER"));
        return nav;
    }

    private String render(String template, Map<String,Object> model, Locale locale, String snapshot) throws Exception {
        var servlet = new MockServletContext();
        try (var context = new GenericWebApplicationContext()) {
            context.setServletContext(servlet);
            var messages = new ResourceBundleMessageSource();
            messages.setBasename("messages");
            messages.setDefaultEncoding("UTF-8");
            context.getBeanFactory().registerSingleton("messageSource", messages);
            context.getBeanFactory().registerSingleton("uiText", new UiText());
            context.getBeanFactory().registerSingleton("displayFormat", new DisplayFormat());
            context.getBeanFactory().registerSingleton("requestDataValueProcessor", new CsrfRequestDataValueProcessor());
            context.refresh();
            servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, context);
            var resolver = new ClassLoaderTemplateResolver();
            resolver.setPrefix("templates/"); resolver.setSuffix(".html");
            resolver.setCharacterEncoding("UTF-8"); resolver.setCacheable(false);
            var engine = new SpringTemplateEngine();
            engine.setTemplateResolver(resolver); engine.setTemplateEngineMessageSource(messages);
            var view = new RenderView(template, engine, locale);
            view.setApplicationContext(context);
            view.setServletContext(servlet); view.setCharacterEncoding("UTF-8");
            var request = new MockHttpServletRequest(servlet, "GET", "/");
            request.addPreferredLocale(locale);
            var csrf = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "presentation-test-token");
            request.setAttribute(CsrfToken.class.getName(), csrf); request.setAttribute("_csrf", csrf);
            var response = new MockHttpServletResponse();
            model.put("customerNav",navigationFixture(model));
            view.render(model, request, response);
            String html = response.getContentAsString();
            if (model.get("currentUser")!=null && !template.startsWith("fragments/")) {
                int sidebars=html.split("class=\"sidebar ",-1).length-1+html.split("class=\"sa-sidebar\"",-1).length-1;
                assertEquals(1,sidebars,"Exactly one sidebar in "+template);
                assertFalse(html.contains("class=\"event-tabs\""));
                assertFalse(html.contains("dashboard-directory"));
            }
            assertFalse(html.contains("??"), "Unresolved translation in " + template);
            assertFalse(html.contains("th:replace="), "Unprocessed fragment in " + template);
            if (snapshot != null) {
                var destination = Path.of("target", "ui-review", snapshot + ".html");
                Files.createDirectories(destination.getParent()); Files.writeString(destination, html);
            }
            return html;
        }
    }

    private Map<String,Object> user() {
        return Map.of("display_name", "Presentation Test", "role", "CLIENT", "number_style", "PLAIN", "date_style", "YMD", "timezone", "Asia/Phnom_Penh", "large_text", false, "high_contrast", false, "reduced_motion", false);
    }

    private Map<String,Object> dashboard() {
        var model = base();
        model.put("currentUser", user());
        for (String key : List.of("q", "status", "type")) model.put(key, "");
        for (String key : List.of("events", "spaces", "types", "activity", "milestones", "dashboardNotices")) model.put(key, List.of());
        model.put("eventCount", 0); model.put("financeSummary", Map.of("allowed_count", 0));
        model.put("view", "cards"); model.put("page", 1); model.put("hasNext", false);
        model.put("pendingReviews", 0); model.put("reviewsByEvent", Map.of());
        return model;
    }

    @Test void publicHomeRendersBothLanguagesWithRealFormsAndLocalAssets() throws Exception {
        var model = base();
        model.put("publicLanding", true);
        String en = render("public/home", model, Locale.ENGLISH, "home-en");
        assertTrue(en.contains("Your wedding. Your memories."));
        assertTrue(en.contains("/css/ceremony-ui.css"));
        assertTrue(en.contains("/css/wedding-home.css"));
        assertTrue(en.contains("/js/wedding-home.js"));
        assertTrue(en.contains("name=\"_csrf\""));
        assertTrue(en.contains("href=\"#how-it-works\""));
        assertTrue(en.contains("href=\"/register\""));
        assertTrue(en.contains("AI-created wedding illustration"));
        assertTrue(en.contains("Only the current wedding owner can access memories"));
        assertFalse(en.contains("/memories/"), "Public page must not embed private media URLs");
        assertEquals(8, en.split("class=\"w-product\"", -1).length - 1);
        String km = render("public/home", model, Locale.forLanguageTag("km"), "home-km");
        assertTrue(km.contains("lang=\"km\""));
        assertFalse(km.contains("Your wedding. Your memories."));
        model.put("currentUser", user());
        String signedIn = render("public/home", model, Locale.ENGLISH, "home-signed-in");
        assertTrue(signedIn.contains("href=\"/dashboard\""));
        assertFalse(signedIn.contains("href=\"/register\""));
        assertTrue(signedIn.contains("action=\"/logout\""));
        String dashboard = render("dashboard/index", dashboard(), Locale.ENGLISH, null);
        assertFalse(dashboard.contains("/css/wedding-home.css"));
        assertFalse(dashboard.contains("class=\"site-footer\""), "Authenticated dashboard must not render the public footer");
    }

    @Test void landingMessagesResolveInBothLanguagesWithoutPlaceholders() throws Exception {
        var resources = Path.of("src", "main", "resources");
        var english = new Properties();
        var khmer = new Properties();
        try (var in = Files.newBufferedReader(resources.resolve("messages.properties"))) { english.load(in); }
        try (var in = Files.newBufferedReader(resources.resolve("messages_km.properties"))) { khmer.load(in); }
        var keys = new TreeSet<String>();
        for (String key : english.stringPropertyNames()) if (key.startsWith("landing.") || key.startsWith("wedding.home.")) keys.add(key);
        assertFalse(keys.isEmpty());
        for (String key : keys) {
            assertTrue(khmer.containsKey(key), "Khmer is missing " + key);
            assertFalse(english.getProperty(key).isBlank(), "English is blank for " + key);
            assertFalse(khmer.getProperty(key).isBlank(), "Khmer is blank for " + key);
        }
        for (String key : khmer.stringPropertyNames()) if (key.startsWith("landing.") || key.startsWith("wedding.home.")) assertTrue(keys.contains(key), "English is missing " + key);
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("km"))) {
            String html = render("public/home", base(), locale, "home-keys-" + locale.getLanguage());
            assertFalse(html.contains("??"), "Unresolved message placeholder in " + locale);
        }
    }

    private Map<String,Object> controlCenter(boolean populated) {
        var model = base();
        var admin = new HashMap<String,Object>(user());
        admin.put("role", "SUPER_ADMIN"); admin.put("id", 1L);
        model.put("currentUser", admin); model.put("adminArea", true);
        model.put("superAdminOverview", true); model.put("controlUnread", populated ? 3L : 0L);
        var stats = new HashMap<String,Object>();
        for (String key : List.of("users","workspaces","events","active_subscriptions","trials","open_invoices",
                "scheduled_invoices","tickets","open_tickets","new_users","activity")) stats.put(key, populated ? 12L : 0L);
        stats.put("as_of", java.sql.Timestamp.valueOf("2026-12-20 08:00:00"));
        model.put("controlStats", stats);
        var growth = new ArrayList<Map<String,Object>>();
        for (int i=0;i<14;i++) growth.add(Map.of("day",LocalDate.of(2026,12,7).plusDays(i),
            "users",populated ? i : 0,"workspaces",populated ? i/2 : 0,"events",populated ? i/3 : 0,"peak",13));
        model.put("growth", growth);
        model.put("subscriptionPlans", populated ? List.of(Map.of("code","PRO","total",5,"overall",5)) : List.of());
        model.put("eventStates", populated ? List.of(Map.of("status","ACTIVE","total",12)) : List.of());
        model.put("platformRevenue", populated ? List.of(Map.of("currency","USD","total",new java.math.BigDecimal("150.00"),
            "refunded",new java.math.BigDecimal("20.00"),"net",new java.math.BigDecimal("130.00"),"transfers",2),
            Map.of("currency","KHR","total",400000,"refunded",0,"net",400000,"transfers",1)) : List.of());
        model.put("recentAccounts", populated ? List.of(Map.of("id",2L,"display_name","Render fixture account","role","CLIENT",
            "lifecycle","ACTIVE","created_at",java.sql.Timestamp.valueOf("2026-12-19 08:00:00"))) : List.of());
        model.put("upcomingEvents", populated ? List.of(Map.of("name","Render fixture celebration","event_date",LocalDate.of(2027,1,20),
            "status","PREPARING","owner","Render fixture owner","workspace","Render fixture workspace")) : List.of());
        model.put("platformActivity", populated ? List.of(Map.of("action","ACCOUNT_STATUS","outcome","SUCCESS",
            "created_at",java.sql.Timestamp.valueOf("2026-12-19 08:00:00"),"actor","Render fixture admin")) : List.of());
        return model;
    }

    @Test void superAdminOverviewRendersBothLanguagesAndEmptyStatesWithoutPrivateLinks() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            for (boolean populated : List.of(false,true)) {
                String html = render("admin/overview",controlCenter(populated),locale,
                    "super-"+locale.getLanguage()+"-"+(populated?"populated":"empty"));
                assertTrue(html.contains("/css/super-admin.css"));
                assertTrue(html.contains("/js/super-admin.js"));
                assertTrue(html.contains("name=\"_csrf\""));
                assertEquals(8, html.split("class=\"sa-metric sa-metric-",-1).length-1);
                assertFalse(html.contains("href=\"/events/"));
                assertFalse(html.contains("password_hash"));
                assertFalse(html.contains("/memories/"));
                assertTrue(html.contains("section=users"));
                assertTrue(html.contains("action=\"/logout\""));
                if (populated) {
                    assertTrue(html.contains("130.00"));
                    assertTrue(html.contains("400000"));
                    assertTrue(html.contains("/admin/users/2"));
                } else {
                    assertTrue(html.contains("class=\"sa-empty\""));
                }
            }
        }
        assertFalse(render("dashboard/index",dashboard(),Locale.ENGLISH,null).contains("super-admin.css"));
    }

    @Test void loginUsesSupportedEmailAndPreservesCsrfAndPasswordControl() throws Exception {
        String html = render("auth/login", base(), Locale.ENGLISH, "login-en");
        assertTrue(html.contains("type=\"email\""));
        assertTrue(html.contains("name=\"username\""));
        assertTrue(html.contains("data-password-toggle=\"login-password\""));
        assertTrue(html.contains("name=\"_csrf\""));
        assertFalse(html.contains("type=\"checkbox\""));
        render("auth/login", base(), Locale.forLanguageTag("km"), "login-km");
    }

    @Test void emptyDashboardDistinguishesFilteredResultsAndHidesUnauthorizedMoney() throws Exception {
        var model = dashboard();
        String initial = render("dashboard/index", model, Locale.ENGLISH, "dashboard-empty");
        assertTrue(initial.contains("first-event-guide"));
        assertFalse(initial.contains("No matching events"));
        model.put("q", "missing");
        String filtered = render("dashboard/index", model, Locale.ENGLISH, "dashboard-filtered");
        assertTrue(filtered.contains("No matching events"));
        assertFalse(filtered.contains("first-event-guide"));
        assertFalse(filtered.contains("Your first wedding starts here"));
        assertFalse(filtered.contains("Original USD"));
        assertTrue(filtered.contains("value=\"missing\""));
    }

    @Test void populatedDashboardKeepsDatesStatusAndEventActions() throws Exception {
        var model = dashboard();
        model.put("events", List.of(Map.of("id", 42L, "name", "Sample ceremony", "status", "ACTIVE", "ceremony_code", "WEDDING", "bride", "Bride", "groom", "Groom", "event_date", LocalDate.of(2027,1,10), "venue", "Sample venue", "event_role", "OWNER")));
        model.put("eventCount", 1);
        model.put("eventStats", Map.of(42L,Map.of("guests",12,"invited",40,"attended",27)));
        String html = render("dashboard/index", model, Locale.ENGLISH, "dashboard-populated");
        assertTrue(html.contains("data-state=\"ACTIVE\""));
        assertTrue(html.contains("/events/42/record"));
        assertTrue(html.contains("/events/42/guests"));
        render("dashboard/index", model, Locale.forLanguageTag("km"), "dashboard-km");
    }

    @Test void singleSidebarRespectsRolesCeremonyFlagsAndDelegatedReadGrants() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("km"))) {
            for (String role : List.of("OWNER", "MANAGER", "FINANCE", "CASHIER", "RECEPTION", "VIEWER", "FAMILY_MEMBER")) {
                var model = dashboard();
                var event = new HashMap<String,Object>();
                event.putAll(Map.of("id",42L,"name","Presentation fixture wedding","status","ACTIVE",
                    "ceremony_code","WEDDING","bride","Bride","groom","Groom","event_date",LocalDate.of(2027,1,10),
                    "venue","Fixture venue","event_role",role));
                event.put("show_invitations", false); event.put("show_seating", false);
                event.put("gift_read", false); event.put("report_read", false);
                model.put("events",List.of(event)); model.put("eventCount",1);
                String html = render("dashboard/index",model,locale,"directory-"+role.toLowerCase()+"-"+locale.getLanguage());
                assertTrue(html.contains("/events/42/tasks"));
                assertFalse(html.contains("dash-card"));
                assertFalse(html.contains("/events/42/invitations"));
                assertFalse(html.contains("/events/42/seating"));
                assertEquals(role.equals("OWNER"),html.contains("/events/42/online-payments"));
                assertEquals(role.equals("OWNER"),html.contains("/events/42/memories"));
                assertEquals(Set.of("OWNER","MANAGER","FINANCE").contains(role),html.contains("/events/42/planning"));
                assertEquals(Set.of("OWNER","MANAGER","FINANCE","CASHIER").contains(role),html.contains("/events/42/gifts"));
                assertFalse(html.contains("class=\"nav-fold\""));
                if (role.equals("VIEWER") || role.equals("FAMILY_MEMBER")) {
                    event.put("gift_read",true); event.put("report_read",true);
                    String delegated=render("dashboard/index",model,locale,null);
                    assertTrue(delegated.contains("/events/42/gifts"));
                    assertTrue(delegated.contains("/events/42/reports"));
                    assertFalse(delegated.contains("/events/42/payments"));
                    assertFalse(delegated.contains("/events/42/planning"));
                }
            }
        }
    }

    @Test void singleSidebarKeepsFamilyHistoryAndBillingBoundaries() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=dashboard();
            for (String role : List.of("OWNER","MANAGER","MEMBER")) {
                model.put("spaces",List.of(Map.of("id",9L,"name","Fixture workspace","access_role",role,
                    "archived",false,"history_allowed",false)));
                String html=render("dashboard/index",model,locale,null);
                assertFalse(html.contains("/workspaces/9/history"));
                assertEquals(role.equals("OWNER"),html.contains("/workspaces/9/billing"));
                assertEquals(!role.equals("MEMBER"),html.contains("/workspaces/9#members"));
            }
            model.put("spaces",List.of(Map.of("id",9L,"name","Fixture workspace","access_role","MEMBER",
                "archived",false,"history_allowed",true)));
            assertTrue(render("dashboard/index",model,locale,null).contains("/workspaces/9/history"));
        }
    }

    @Test void attendanceRendersRealCountsAndPreservesCsrf() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=base(); model.put("currentUser",user());
            model.put("event",Map.of("id",42L,"name","Fixture wedding","status","ACTIVE"));
            model.put("summary",Map.of("households",12,"invited",40,"attended",27,"rate",67.5));
            model.put("returnTo","ATTENDANCE"); model.put("canRecord",true); model.put("canExportAttendance",true);
            for (String key : List.of("directory","groups","staffList")) model.put(key,List.of());
            model.put("side", ""); model.put("page",1); model.put("hasNext",false);
            String html=render("event/attendance",model,locale,"attendance-"+locale.getLanguage());
            assertTrue(html.contains("max=\"40\"")); assertTrue(html.contains("value=\"27\""));
            assertTrue(html.contains("/events/42/attendance/walk-in"));
            assertTrue(html.contains("name=\"_csrf\""));
            model.put("summary",Map.of("households",0,"invited",0,"attended",0,"rate",0));
            assertFalse(render("event/attendance",model,locale,null).contains("<progress"));
        }
    }

    @Test void seatingCapacityAndTasksRenderBilinguallyWithoutRemovingActions() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=base(); model.put("currentUser",user());
            model.put("event",Map.of("id",42L,"name","Fixture wedding","status","ACTIVE"));
            model.put("manager",true); model.put("editable",true); model.put("q",""); model.put("unassigned",false);
            model.put("tables",List.of(Map.of("id",7L,"name","Family table","capacity",10,"occupied",6,"zone","Main hall","side","SHARED","vip",false)));
            model.put("directory",List.of()); model.put("page",1); model.put("hasNext",false);
            String seats=render("event/seating",model,locale,"seating-"+locale.getLanguage());
            assertTrue(seats.contains("max=\"10\"")); assertTrue(seats.contains("value=\"6\""));
            assertTrue(seats.contains("name=\"_csrf\""));
            assertTrue(seats.contains("/events/42/tables"));

            model.put("manage",true); model.put("milestones",List.of()); model.put("staff",List.of(Map.of("id",1L,"display_name","Fixture owner")));
            var task=new HashMap<String,Object>();
            for (String key : List.of("readiness_check","milestone_name","prerequisite_name","start_date","milestone_id","prerequisite")) task.put(key,null);
            task.putAll(Map.of("id",3L,"title","Confirm venue","details","Fixture task","status","IN_PROGRESS","priority","HIGH",
                "display_name","Fixture owner","assignee",1L,"due_date",java.sql.Date.valueOf("2027-01-10"),"overdue",false));
            var tasks=List.<Map<String,Object>>of(task);
            model.put("tasks",tasks); model.put("comments",Map.of(3L,List.of())); model.put("checks",Map.of(3L,List.of())); model.put("assignments",Map.of());
            model.put("calendar",com.assignment.chamnongdai.service.TaskCalendar.build(tasks,"WEEK",LocalDate.of(2027,1,10),"ALL",false));
            String board=render("event/tasks",model,locale,"tasks-"+locale.getLanguage());
            assertTrue(board.contains("0 / 1"));
            assertTrue(board.contains("/events/42/tasks/status"));
            assertTrue(board.contains("name=\"_csrf\""));
        }
    }

    @Test void planningVisualsRetainCurrencyAndReviewBoundaries() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=base(); model.put("currentUser",user());
            model.put("event",Map.of("id",42L,"name","Fixture wedding","status","ACTIVE"));
            model.put("role","FINANCE"); model.put("actor",1L);
            for (String key : List.of("categories","reusableVendors","vendors","budgets","expenses","postings","quotes","fundingAccounts","reviewHistory","net")) model.put(key,List.of());
            model.put("hiddenReviewActions",Set.of());
            model.put("summary",List.of(Map.of("category","Venue","currency","USD","planned",1000,"committed",600,"paid",400,"available",400,"utilization",60)));
            String html=render("event/planning",model,locale,"planning-"+locale.getLanguage());
            assertTrue(html.contains("max=\"1000\"")); assertTrue(html.contains("value=\"600\""));
            assertTrue(html.contains("USD")); assertTrue(html.contains("/events/42/planning/expenses"));
            assertFalse(html.contains("/events/42/planning/vendors/reuse"));
            assertTrue(html.contains("name=\"_csrf\""));
        }
    }

    @Test void calendarViewsRenderTheSharedScheduleModelInBothLanguages() throws Exception {
        var entry=Map.<String,Object>of("event_id",42L,"day",LocalDate.of(2027,1,10),"kind","Ceremony",
            "title","Presentation ceremony","name","Fixture wedding","start_time","09:00");
        var model=base(); model.put("currentUser",user()); model.put("date",LocalDate.of(2027,1,10));
        model.put("period","MONTH"); model.put("from",LocalDate.of(2027,1,1)); model.put("until",LocalDate.of(2027,1,31));
        model.put("previous",LocalDate.of(2026,12,1)); model.put("next",LocalDate.of(2027,2,1));
        model.put("entries",List.of(entry)); model.put("entryCount",1); model.put("ceremonyCount",1); model.put("taskCount",0); model.put("scheduleCount",0);
        model.put("days",List.of(Map.of("date",LocalDate.of(2026,12,27),"inPeriod",false,"entries",List.of(),"count",0),
            Map.of("date",LocalDate.of(2027,1,10),"inPeriod",true,"entries",List.of(entry),"count",1)));
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            model.put("period","MONTH");
            String month=render("dashboard/calendar",model,locale,null);
            assertTrue(month.contains("calendar-month-view"), "month view missing"); assertTrue(month.contains("Presentation ceremony"), "event missing");
            assertTrue(month.contains("calendar-weekdays"), "weekday row missing"); assertFalse(month.contains("??"), "translation missing");
            model.put("period","WEEK");
            String week=render("dashboard/calendar",model,locale,null);
            assertTrue(week.contains("calendar-agenda")); assertTrue(week.contains("09:00"));
        }
    }

    private Map<String,Object> weddingPage() {
        var model=base(); model.put("currentUser",user());
        var event=new HashMap<String,Object>();
        event.putAll(Map.of("id",42L,"name","Fixture wedding","status","ACTIVE","ceremony_code","WEDDING",
            "bride","Bride","groom","Groom","event_date",LocalDate.of(2027,1,10),"venue","Fixture venue"));
        event.put("show_invitations",true); event.put("show_seating",true);
        model.put("event",event); model.put("eventRole","OWNER");
        for (String key : List.of("canManage","canFinance","canRecord","canReview","canGuests","readGifts","readReports")) model.put(key,true);
        model.put("page",1); model.put("hasNext",false); model.put("q","");
        return model;
    }

    @Test void guestCreationStaysOnTheDirectoryPageAndBeforeResults() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=weddingPage();
            var filter=new HashMap<String,Object>(); filter.putAll(Map.of("side","","stateCode","ACTIVE","sort","NAME")); filter.put("group",null); model.put("filter",filter);
            model.put("guests",List.of()); model.put("groups",List.of());
            String html=render("event/guests",model,locale,"guests-"+locale.getLanguage());
            assertTrue(html.indexOf("id=\"guest-editor\"") < html.indexOf("id=\"guest-directory\""));
            assertTrue(html.contains("/events/42/guests/save"));
            assertTrue(html.contains("name=\"duplicateReason\""));
            assertTrue(html.contains("name=\"_csrf\""));
        }
    }

    @Test void invitationsMemoriesAndProvidersKeepTheirRealFormsAndAvailability() throws Exception {
        for (Locale locale : List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var model=weddingPage();
            model.put("manager",true); model.put("editable",true); model.put("canPublishBank",false);
            model.put("galleryChoices",List.of()); model.put("directory",List.of()); model.put("status","");
            model.put("summary",Map.of("replied",0,"households",0,"response_rate",0,"people",0,"submitted",0,"acknowledged",0));
            String invitations=render("event/invitations",model,locale,"invitations-"+locale.getLanguage());
            assertTrue(invitations.contains("/events/42/invitations/publish"));
            assertTrue(invitations.contains("name=\"photoConsent\"")==false, "Consent field appears only with selectable photos");
            assertTrue(invitations.contains("name=\"_csrf\""));

            model.put("memoryLimitMb",10); model.put("memories",List.of());
            String memories=render("event/memories",model,locale,"memories-"+locale.getLanguage());
            assertTrue(memories.contains("enctype=\"multipart/form-data\""));
            assertTrue(memories.contains("/events/42/memories"));
            assertTrue(memories.contains("name=\"_csrf\""));

            model.put("canStoreSecrets",true); model.put("summary",List.of()); model.put("recent",List.of());
            model.put("configs",List.of(Map.of("provider","ABA","implemented",false,"merchantId","","hasSecret",false,"enabled",false),
                Map.of("provider","ACLEDA","implemented",false,"merchantId","","hasSecret",false,"enabled",false)));
            String payments=render("event/payments",model,locale,"payments-"+locale.getLanguage());
            assertTrue(payments.contains("/events/42/online-payments/ABA"));
            assertTrue(payments.contains("/events/42/online-payments/ACLEDA"));
            assertEquals(2,payments.split("disabled=\"disabled\"",-1).length-1);
            assertTrue(payments.contains("type=\"password\""));
            assertTrue(payments.contains("name=\"_csrf\""));
        }
    }

    @Test void eventHeaderContainsContextWithoutAnotherMenu() throws Exception {
        var model=base();
        model.put("event",Map.of("id",42L,"name","Fixture wedding","status","ACTIVE","ceremony_code","WEDDING","bride","Bride","groom","Groom","event_date","2027-01-10"));
        model.put("eventRole","OWNER");
        String header=render("fragments/event-nav",model,Locale.ENGLISH,null);
        assertTrue(header.contains("Fixture wedding"));
        assertFalse(header.contains("<nav"));
        assertFalse(header.contains("/cash"));
        model.put("eventRole","FAMILY_MEMBER");
        assertFalse(render("fragments/event-nav",model,Locale.forLanguageTag("km"),null).contains("<nav"));
    }
}
