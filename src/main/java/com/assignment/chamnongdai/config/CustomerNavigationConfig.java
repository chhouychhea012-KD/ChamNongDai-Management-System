package com.assignment.chamnongdai.config;

import com.assignment.chamnongdai.service.CustomerNavigation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CustomerNavigationConfig implements WebMvcConfigurer {
    private final CustomerNavigation navigation;
    public CustomerNavigationConfig(CustomerNavigation navigation) { this.navigation=navigation; }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public void postHandle(HttpServletRequest request,HttpServletResponse response,Object handler,ModelAndView view) {
                if (view==null || view.getViewName()==null || view.getViewName().startsWith("redirect:")
                        || view.getViewName().startsWith("forward:") || response.getStatus()>=400) return;
                var model=view.getModel();
                if (Boolean.TRUE.equals(model.get("adminArea")) || Boolean.TRUE.equals(model.get("superAdminOverview"))) return;
                if (model.get("currentUser") instanceof Map<?,?> user && user.get("id") instanceof Number actor)
                    view.addObject("customerNav",navigation.context(actor.longValue(),request));
            }
        });
    }
}
