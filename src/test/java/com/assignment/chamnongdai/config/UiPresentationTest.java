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
        String en = render("public/home", base(), Locale.ENGLISH, "home-en");
        assertTrue(en.contains("Preserve Your ChamNongDai"));
        assertTrue(en.contains("/css/ceremony-ui.css"));
        assertTrue(en.contains("name=\"_csrf\""));
        assertTrue(en.contains("href=\"#how-it-works\""));
        String km = render("public/home", base(), Locale.forLanguageTag("km"), "home-km");
        assertTrue(km.contains("lang=\"km\""));
        assertFalse(km.contains("Preserve Your ChamNongDai"));
    }

    @Test void landingMessagesResolveInBothLanguagesWithoutPlaceholders() throws Exception {
        var resources = Path.of("src", "main", "resources");
        var english = new Properties();
        var khmer = new Properties();
        try (var in = Files.newBufferedReader(resources.resolve("messages.properties"))) { english.load(in); }
        try (var in = Files.newBufferedReader(resources.resolve("messages_km.properties"))) { khmer.load(in); }
        var keys = new TreeSet<String>();
        for (String key : english.stringPropertyNames()) if (key.startsWith("landing.")) keys.add(key);
        assertFalse(keys.isEmpty());
        for (String key : keys) {
            assertTrue(khmer.containsKey(key), "Khmer is missing " + key);
            assertFalse(english.getProperty(key).isBlank(), "English is blank for " + key);
            assertFalse(khmer.getProperty(key).isBlank(), "Khmer is blank for " + key);
        }
        for (String key : khmer.stringPropertyNames()) if (key.startsWith("landing.")) assertTrue(keys.contains(key), "English is missing " + key);
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("km"))) {
            String html = render("public/home", base(), locale, "home-keys-" + locale.getLanguage());
            assertFalse(html.contains("??"), "Unresolved message placeholder in " + locale);
        }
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
