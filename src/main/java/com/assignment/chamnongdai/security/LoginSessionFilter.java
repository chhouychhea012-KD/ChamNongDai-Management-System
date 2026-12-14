package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.service.RequestLimits;
import com.assignment.chamnongdai.service.SecondFactorService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class LoginSessionFilter extends OncePerRequestFilter {
    private final LoginSessions sessions;
    private final RequestLimits limits;
    private final SecondFactorService factors;
    private final LoginDestination destinations;

    LoginSessionFilter(LoginSessions sessions, RequestLimits limits, SecondFactorService factors, LoginDestination destinations) {
        this.sessions = sessions;
        this.limits = limits;
        this.factors = factors;
        this.destinations = destinations;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if ("/login".equals(path) && "POST".equals(request.getMethod()) && !allowPassword(request, response)) return;
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "/login".equals(path) || "/logout".equals(path)) {
            chain.doFilter(request, response);
            return;
        }
        var session = request.getSession(false);
        var row = session != null && session.getAttribute(SecurityConfig.LOGIN_KEY) instanceof UUID key
            ? sessions.active(key, authentication) : null;
        if (row == null) {
            SecurityContextHolder.clearContext();
            if (session != null) session.invalidate();
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        boolean needsFactor = Boolean.TRUE.equals(row.get("enrolled")) || (factors.requireAdmin() && !"CLIENT".equals(row.get("role")));
        if (needsFactor && row.get("second_factor_at") == null && !challengePage(path)) {
            destinations.saveRequest(request, response);
            response.sendRedirect(request.getContextPath() + "/account/mfa");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean allowPassword(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String key = LoginSessions.accountKey(request);
        long retry = limits.retryAfter(key);
        if (!limits.allow("login-ip:" + request.getRemoteAddr(), 160, 300)) retry = 300;
        if (retry == 0 && !limits.allow("login:" + key, 12, 300)) retry = 300;
        if (retry == 0) return true;
        response.setHeader("Retry-After", Long.toString(retry));
        response.sendError(429);
        return false;
    }

    private static boolean challengePage(String path) {
        return path.equals("/account/mfa") || path.startsWith("/account/mfa/") || path.startsWith("/css/")
            || path.startsWith("/js/") || path.startsWith("/vendor/") || path.startsWith("/images/");
    }
}
