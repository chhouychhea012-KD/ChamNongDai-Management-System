package com.assignment.chamnongdai.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.Instant;
import java.util.regex.Pattern;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

/** Keep only an application-relative page for navigation after authentication. */
public final class LoginDestination implements RequestCache {
    private static final String KEY = LoginDestination.class.getName();
    private static final Pattern PAGE = Pattern.compile(
        "/(?:dashboard|profile|notifications|account/security|workspaces|admin|events)(?:/[A-Za-z0-9_-]{1,80}){0,8}");
    private record Destination(String path, long expires) implements Serializable {}

    @Override
    public void saveRequest(HttpServletRequest request, HttpServletResponse response) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("GET".equals(request.getMethod()) && request.getQueryString() == null && PAGE.matcher(path).matches()) {
            request.getSession().setAttribute(KEY, new Destination(path, Instant.now().plusSeconds(600).getEpochSecond()));
        }
    }

    public static String consume(HttpSession session, boolean admin) {
        Object value = session.getAttribute(KEY);
        session.removeAttribute(KEY);
        if (value instanceof Destination saved && saved.expires() > Instant.now().getEpochSecond()
                && (admin || !(saved.path().equals("/admin") || saved.path().startsWith("/admin/")))) {
            return saved.path();
        }
        return admin ? "/admin" : "/dashboard";
    }

    // Never replay a saved request body, parameters, headers or cookies.
    @Override public SavedRequest getRequest(HttpServletRequest request, HttpServletResponse response) { return null; }
    @Override public HttpServletRequest getMatchingRequest(HttpServletRequest request, HttpServletResponse response) { return null; }
    @Override public void removeRequest(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) session.removeAttribute(KEY);
    }
}
