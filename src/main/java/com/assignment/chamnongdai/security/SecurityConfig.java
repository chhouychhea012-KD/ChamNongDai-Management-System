package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import com.assignment.chamnongdai.service.IdentityService;
import com.assignment.chamnongdai.service.RequestLimits;
import com.assignment.chamnongdai.service.SecondFactorService;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;

@Configuration
public class SecurityConfig {
    public static final String LOGIN_KEY=SecurityConfig.class.getName()+".login";
    @Bean PasswordEncoder passwordEncoder() {
        var bcrypt = new BCryptPasswordEncoder(12);
        return new PasswordEncoder() {
            @Override public String encode(CharSequence raw) { return bcrypt.encode(raw); }
            @Override public boolean matches(CharSequence raw, String encoded) {
                return AccountService.bcryptInputFits(raw) && bcrypt.matches(raw, encoded);
            }
            @Override public boolean upgradeEncoding(String encoded) { return bcrypt.upgradeEncoding(encoded); }
        };
    }
    @Bean SessionLocaleResolver localeResolver(com.assignment.chamnongdai.service.ScopedSettings settings) {
        var resolver=new SessionLocaleResolver();
        resolver.setDefaultLocale(Locale.ENGLISH);
        resolver.setDefaultLocaleFunction(request->Locale.forLanguageTag(settings.requestValues(request).get("locale")));
        return resolver;
    }
    @Bean UserDetailsService users(Store db,@org.springframework.beans.factory.annotation.Value("${APP_REQUIRE_VERIFIED_EMAIL:false}") boolean verificationRequired) {
        return email -> {
            if (email == null || email.length() > 254) throw new UsernameNotFoundException("Invalid credentials");
            var rows=db.rows("SELECT email,password_hash,role,enabled,verified_at,lifecycle FROM app_user WHERE email=?",email.strip().toLowerCase(Locale.ROOT));
            if (rows.isEmpty()) throw new UsernameNotFoundException("Invalid credentials");
            var user=rows.getFirst();
            boolean active = Boolean.TRUE.equals(user.get("enabled")) && "ACTIVE".equals(user.get("lifecycle"));
            boolean needsVerification = verificationRequired && "CLIENT".equals(user.get("role")) && user.get("verified_at")==null;
            return new AccountPrincipal((String)user.get("email"), (String)user.get("password_hash"),
                (String)user.get("role"), active && !needsVerification);
        };
    }
    @Bean SecurityFilterChain security(HttpSecurity http, LoginSessions sessions, RequestLimits limits,
            SessionLocaleResolver locales, SecondFactorService factors, DeniedActionAudit denials) throws Exception {
        var destinations = new LoginDestination();
        var gate = new LoginSessionFilter(sessions, limits, factors, destinations);
        return http.csrf(csrf -> csrf.ignoringRequestMatchers("/payments/callback/*")).authorizeHttpRequests(auth -> auth
            .requestMatchers("/shared-receipt","/","/about","/features","/help","/faq","/pricing","/contact","/terms","/privacy-policy",
                "/login","/register","/forgot-password","/reset-password","/verify-email","/resend-verification","/language",
                "/sitemap.xml","/vendor/**","/css/**","/images/**","/js/**","/error").permitAll()
            .requestMatchers(HttpMethod.GET,"/invite/{token}","/invite/{token}/media/{image}").permitAll()
            .requestMatchers(HttpMethod.POST,"/invite/{token}/rsvp","/invite/{token}/language","/invite/{token}/unsubscribe","/invite/{token}/received").permitAll()
            .requestMatchers(HttpMethod.GET,"/give/{token}").permitAll()
            .requestMatchers(HttpMethod.POST,"/give/{token}","/give/{token}/language").permitAll()
            .requestMatchers(HttpMethod.POST,"/payments/callback/{provider}").permitAll()
            .requestMatchers(HttpMethod.POST,"/give/{token}/pay").permitAll()
            .requestMatchers(HttpMethod.GET,"/give/{token}/pay/{payment}").permitAll()
            .requestMatchers(HttpMethod.GET,"/admin/roles","/admin/permissions").hasRole("SUPER_ADMIN")
            .requestMatchers("/admin/settings","/admin/settings/**").hasRole("SUPER_ADMIN")
            .requestMatchers("/admin/**").hasAnyRole("ADMIN","SUPER_ADMIN").anyRequest().authenticated())
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(
                "default-src 'self'; style-src 'self'; font-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'")))
            .addFilterAfter(new DeniedActionFilter(denials),org.springframework.security.web.context.SecurityContextHolderFilter.class)
            .addFilterBefore(gate,UsernamePasswordAuthenticationFilter.class)
            .formLogin(f -> f.loginPage("/login").successHandler((request,response,authentication) -> {
                var session = request.getSession();
                var started = sessions.start((AccountPrincipal)authentication.getPrincipal(), session.getAttribute(LOGIN_KEY));
                if (started == null) {
                    org.springframework.security.core.context.SecurityContextHolder.clearContext();
                    session.invalidate();
                    response.sendRedirect(request.getContextPath() + "/login?error");
                    return;
                }
                session.setAttribute(LOGIN_KEY, started.key());
                limits.loginSucceeded(IdentityService.digest(authentication.getName()));
                locales.setLocale(request, response, null);
                boolean admin = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().endsWith("_ADMIN"));
                response.sendRedirect(request.getContextPath() + LoginDestination.consume(session, admin));
            }).failureHandler((request,response,exception) -> {
                limits.loginFailed(LoginSessions.accountKey(request));
                sessions.rejected(request);
                response.sendRedirect(request.getContextPath() + "/login?error");
            }).permitAll())
            .requestCache(c -> c.requestCache(destinations))
            .logout(l -> l.addLogoutHandler((request,response,authentication) -> {
                var session=request.getSession(false);
                if (session!=null && session.getAttribute(LOGIN_KEY) instanceof UUID key)
                    sessions.revoke(key);
            }).logoutSuccessUrl("/").invalidateHttpSession(true).deleteCookies("JSESSIONID"))
            .build();
    }
}
