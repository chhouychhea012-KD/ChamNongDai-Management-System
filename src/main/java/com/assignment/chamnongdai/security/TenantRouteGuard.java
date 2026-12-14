package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.service.WorkspaceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Checks membership before MVC binds form values or renders validation errors.
 * Services still check action-specific permissions and recheck membership under write locks.
 */
@Configuration(proxyBeanMethods = false)
public class TenantRouteGuard implements WebMvcConfigurer, HandlerInterceptor {
    private final Access access;
    private final WorkspaceService workspaces;

    public TenantRouteGuard(Access access, WorkspaceService workspaces) {
        this.access = access;
        this.workspaces = workspaces;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/events/**", "/workspaces/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String route = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        if (route.startsWith("/events/{") || route.startsWith("/workspaces/{")) {
            Map<?, ?> variables = (Map<?, ?>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            String tenantVariable = route.substring(route.indexOf('{') + 1, route.indexOf('}')).split(":", 2)[0];
            long tenant = positiveId(variables.get(tenantVariable));
            long actor = access.id(request.getUserPrincipal());
            if (route.startsWith("/events/")) {
                access.eventRole(tenant, actor);
                request.setAttribute(DeniedActionFilter.EVENT,tenant);
                String suffix=route.substring(route.indexOf('}')+1);
                if (suffix.equals("/seating") || suffix.startsWith("/seating/"))
                    access.checkCeremonyModule(tenant,"seating");
                if (suffix.equals("/invitations") || suffix.startsWith("/invitations/"))
                    access.checkCeremonyModule(tenant,"invitations");
            } else {
                workspaces.scope(tenant, actor, false);
                request.setAttribute(DeniedActionFilter.WORKSPACE,tenant);
            }
        }
        return true;
    }

    private static long positiveId(Object value) {
        try {
            long id = Long.parseLong(String.valueOf(value));
            if (id > 0) return id;
        } catch (NumberFormatException ignored) {
            // Invalid identifiers use the same response as values outside the supported range.
        }
        throw new IllegalArgumentException("Invalid event or workspace identifier");
    }
}
