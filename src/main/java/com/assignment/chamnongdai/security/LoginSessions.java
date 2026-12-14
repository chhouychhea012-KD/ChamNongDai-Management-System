package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.config.RequestCorrelation;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.IdentityService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginSessions {
    private final Store db;

    public LoginSessions(Store db) { this.db = db; }

    static String normalizedName(HttpServletRequest request) {
        String name = request.getParameter("username");
        return name == null || name.length() > 254 ? "" : name.strip().toLowerCase(Locale.ROOT);
    }

    static String accountKey(HttpServletRequest request) {
        return IdentityService.digest(normalizedName(request));
    }

    void rejected(HttpServletRequest request) {
        db.update("""
            INSERT INTO audit_log(actor_id,action,detail,correlation_id)
            VALUES((SELECT id FROM app_user WHERE email=?),'LOGIN_FAILED','Password sign-in rejected',?)
            """, normalizedName(request), RequestCorrelation.current());
    }

    public record Started(UUID key, Locale locale) {}

    @Transactional
    public Started start(AccountPrincipal principal, Object previous) {
        var users = db.rows("SELECT id,locale,password_hash,role FROM app_user WHERE email=? AND enabled AND lifecycle='ACTIVE' FOR UPDATE",
            principal.getUsername());
        if (users.isEmpty()) return null;
        var user = users.getFirst();
        if (!principal.current((String)user.get("password_hash"))
                || principal.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_" + user.get("role")))) return null;
        if (previous instanceof UUID key) revoke(key);
        UUID key = UUID.randomUUID();
        db.update("INSERT INTO account_session(session_key,user_id) VALUES(?,?)", key, user.get("id"));
        db.update("UPDATE app_user SET last_login=now() WHERE id=?", user.get("id"));
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'LOGIN_PASSWORD_ACCEPTED','Password accepted',?)",
            user.get("id"), RequestCorrelation.current());
        return new Started(key, Locale.forLanguageTag((String) user.get("locale")));
    }

    Map<String,Object> active(UUID key, Authentication authentication) {
        var sessions = db.rows("""
            SELECT s.second_factor_at,u.role,u.mfa_secret IS NOT NULL AS enrolled
            FROM account_session s JOIN app_user u ON u.id=s.user_id
            WHERE s.session_key=? AND u.email=? AND u.enabled AND u.lifecycle='ACTIVE'
              AND s.revoked_at IS NULL AND s.expires_at>now() AND s.last_seen>now()-interval '30 minutes'
            """, key, authentication.getName());
        if (sessions.isEmpty()) return null;
        var row = sessions.getFirst();
        String role = "ROLE_" + row.get("role");
        if (authentication.getAuthorities().stream().noneMatch(a -> role.equals(a.getAuthority()))) return null;
        db.update("UPDATE account_session SET last_seen=now() WHERE session_key=? AND last_seen<now()-interval '1 minute'", key);
        return row;
    }

    void revoke(UUID key) {
        db.update("UPDATE account_session SET revoked_at=now() WHERE session_key=? AND revoked_at IS NULL", key);
    }
}
