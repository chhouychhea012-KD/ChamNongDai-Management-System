package com.assignment.chamnongdai.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

final class DeniedActionFilter extends OncePerRequestFilter {
    static final String EVENT = DeniedActionFilter.class.getName()+".event";
    static final String WORKSPACE = DeniedActionFilter.class.getName()+".workspace";
    private final DeniedActionAudit audit;

    DeniedActionFilter(DeniedActionAudit audit) { this.audit=audit; }

    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        // Retain the server-authenticated identity even if downstream session validation clears the context.
        var auth=SecurityContextHolder.getContext().getAuthentication();
        chain.doFilter(request,response);
        if (response.getStatus()!=403 || auth==null || !auth.isAuthenticated()
                || !(auth.getPrincipal() instanceof AccountPrincipal)) return;
        Object handler=request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        String operation=handler instanceof HandlerMethod method
                ? method.getBeanType().getSimpleName()+"."+method.getMethod().getName()
                : "SecurityFilterChain";
        audit.record(auth.getName(),operation,(Long)request.getAttribute(EVENT),(Long)request.getAttribute(WORKSPACE));
    }
}
