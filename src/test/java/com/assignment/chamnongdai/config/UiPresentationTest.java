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
            view.render(model, request, response);
            String html = response.getContentAsString();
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
        assertFalse(render("dashboard/index", dashboard(), Locale.ENGLISH, null).contains("/css/wedding-home.css"));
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
        String html = render("dashboard/index", model, Locale.ENGLISH, "dashboard-populated");
        assertTrue(html.contains("data-state=\"ACTIVE\""));
        assertTrue(html.contains("/events/42/record"));
        assertTrue(html.contains("/events/42/guests"));
        render("dashboard/index", model, Locale.forLanguageTag("km"), "dashboard-km");
    }

    @Test void eventMenusRespectExistingFinancialAndManagementGrants() throws Exception {
        var model = base();
        model.put("event", Map.of("id", 42L, "name", "Sample ceremony", "status", "ACTIVE", "ceremony_code", "WEDDING", "bride", "Bride", "groom", "Groom", "event_date", "2027-01-10"));
        model.put("eventRole", "FAMILY_MEMBER");
        for (String grant : List.of("canRecord", "canReview", "canManage", "readGifts", "readReports")) model.put(grant, false);
        String family = render("fragments/event-nav", model, Locale.ENGLISH, null);
        assertFalse(family.contains("/cash")); assertFalse(family.contains("/reports"));
        assertFalse(family.contains("/guests")); assertFalse(family.contains("/team"));
        assertTrue(family.contains("/tasks"));
        model.put("eventRole", "OWNER");
        for (String grant : List.of("canRecord", "canReview", "canManage", "readGifts", "readReports")) model.put(grant, true);
        String owner = render("fragments/event-nav", model, Locale.ENGLISH, "event-navigation");
        for (String path : List.of("/cash", "/reports", "/guests", "/team", "/paper-intake", "/approvals")) assertTrue(owner.contains(path));
    }
}
