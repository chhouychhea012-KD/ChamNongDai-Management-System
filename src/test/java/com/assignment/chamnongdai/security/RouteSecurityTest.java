package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import com.assignment.chamnongdai.service.WeddingService;
import jakarta.servlet.Filter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_DB_TESTS", matches = "true")
class RouteSecurityTest {
    @Autowired WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") Filter security;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired Store db;

    private record Route(String method, String pattern) {
        String key() { return method + " " + pattern; }

        String fixturePath(long event, long workspace) {
            return pattern.replaceFirst("^/events/\\{(?:event|id)\\}", "/events/" + event)
                    .replaceFirst("^/workspaces/\\{(?:space|id)\\}", "/workspaces/" + workspace)
                    .replaceAll("\\{[^}]+}", "1");
        }
    }

    private Set<Route> routes() {
        Set<Route> result = new HashSet<>();
        mappings.getHandlerMethods().forEach((info, handler) -> {
            if (!handler.getBeanType().getPackageName().equals("com.assignment.chamnongdai.controller")) return;
            assertFalse(info.getMethodsCondition().getMethods().isEmpty(), handler.toString());
            for (var method : info.getMethodsCondition().getMethods()) {
                for (String pattern : info.getPatternValues()) {
                    assertTrue(result.add(new Route(method.name(), pattern)), method + " " + pattern);
                }
            }
        });
        result.add(new Route("POST", "/login"));
        result.add(new Route("POST", "/logout"));
        return result;
    }

    @Test void documentedRoutesMatchRegisteredMethodsAndPatterns() throws Exception {
        var actual = new TreeSet<String>();
        routes().forEach(route -> actual.add(route.key()));
        var documented = new TreeSet<String>();
        for (String line : Files.readAllLines(Path.of("docs/ROUTES.md"))) {
            if (!line.startsWith("| GET |") && !line.startsWith("| POST |")) continue;
            String[] columns = line.split("\\|");
            String key = columns[1].strip() + " " + columns[2].strip().replace("`", "");
            assertTrue(documented.add(key), key);
            assertFalse(columns[4].isBlank(), key);
        }
        assertEquals(actual, documented);
    }

    private record Session(MockHttpSession session, CsrfToken token) {}

    private Session tokens(MockMvc mvc, MockHttpSession session) throws Exception {
        var request = mvc.perform(get("/login").servletPath("/login").session(session))
                .andReturn().getRequest();
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        token.getToken();
        return new Session((MockHttpSession) request.getSession(), token);
    }

    private MockHttpServletRequestBuilder form(Route route, String path, Session login) {
        var request = request(HttpMethod.valueOf(route.method), path).servletPath(path)
                .accept("text/html").session(login.session);
        if (route.method.equals("POST")) request.param(login.token.getParameterName(), login.token.getToken());
        return request;
    }

    @Test void requestBoundariesHoldForTheWholeMvcInventory() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String suffix = UUID.randomUUID().toString();
        String password = "RouteFixturePassword123!";
        String outsider = "outside-" + suffix + "@example.test";
        long owner = accounts.register("Owner", "owner-" + suffix + "@example.test", password);
        long visitor = accounts.register("Unassigned client", outsider, password);
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?", visitor);
        long event = weddings.create(owner, "Route fixture", "A", "B", "Hall", LocalDate.now(), "4000");
        long workspace = ((Number) db.one("SELECT workspace_id FROM wedding WHERE id=?", event).get("workspace_id")).longValue();

        var publicSession = tokens(mvc, new MockHttpSession());
        var signIn = tokens(mvc, new MockHttpSession());
        var login = mvc.perform(form(new Route("POST", "/login"), "/login", signIn)
                .param("username", outsider).param("password", password)).andReturn();
        assertEquals("/dashboard", login.getResponse().getRedirectedUrl());
        var authenticated = tokens(mvc, (MockHttpSession) login.getRequest().getSession());

        int csrf = 0, privateRoutes = 0, tenantRoutes = 0, adminRoutes = 0;
        for (var route : routes()) {
            String path = route.fixturePath(event, workspace);
            if (route.method.equals("POST") && !route.pattern.equals("/payments/callback/{provider}")) {
                for (var caller : new Session[] {publicSession, authenticated}) {
                    var result = mvc.perform(post(path).servletPath(path).session(caller.session)).andReturn();
                    assertEquals(403, result.getResponse().getStatus(), "Missing CSRF on " + route.key());
                    assertNull(result.getHandler(), "POST reached MVC without CSRF on " + route.key());
                }
                csrf++;
            }
            boolean eventScoped = route.pattern.startsWith("/events/{");
            boolean workspaceScoped = route.pattern.startsWith("/workspaces/{");
            boolean admin = route.pattern.equals("/admin") || route.pattern.startsWith("/admin/");
            if (eventScoped || workspaceScoped || admin) {
                var response = mvc.perform(form(route, path, authenticated)).andReturn().getResponse();
                assertEquals(403, response.getStatus(), "Unauthorized account on " + route.key());
                if (admin) adminRoutes++; else tenantRoutes++;
            }
            if (privateRoute(route.pattern)) {
                var response = mvc.perform(form(route, path, publicSession)).andReturn().getResponse();
                assertEquals(302, response.getStatus(), "Sign-in required on " + route.key());
                assertTrue(response.getRedirectedUrl().endsWith("/login"), route.key());
                privateRoutes++;
            }
        }
        System.out.printf("MVC access contract: %d routes; %d POST CSRF checks; %d sign-in checks; "
                + "%d tenant boundaries; %d platform administrator boundaries%n",
                routes().size(), csrf, privateRoutes, tenantRoutes, adminRoutes);
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'RECEPTION')", event, visitor);
        String overviewPath = "/events/" + event;
        var overview = mvc.perform(form(new Route("GET", overviewPath), overviewPath, authenticated))
                .andReturn().getModelAndView();
        assertNotNull(overview);
        assertEquals("event/overview", overview.getViewName());
        var view = overview.getModel();
        var wedding = (Map<?, ?>) view.get("event");
        assertFalse(wedding.containsKey("fx"));
        assertFalse(view.containsKey("totals"));
        assertFalse(view.containsKey("sides"));
        var dashboard = mvc.perform(form(new Route("GET", "/dashboard"), "/dashboard", authenticated))
                .andReturn().getModelAndView();
        assertNotNull(dashboard);
        assertEquals(Map.of("allowed_count", 0L), dashboard.getModel().get("financeSummary"));
    }

    private static boolean privateRoute(String path) {
        return !path.startsWith("/invite/") && !path.startsWith("/give/") && !Set.of("/", "/about", "/features", "/help", "/faq", "/pricing",
                "/contact", "/terms", "/privacy-policy", "/sitemap.xml", "/shared-receipt", "/language", "/images/platform-logo",
                "/payments/callback/{provider}", "/login", "/logout", "/register", "/forgot-password", "/reset-password", "/verify-email",
                "/resend-verification").contains(path);
    }
}
