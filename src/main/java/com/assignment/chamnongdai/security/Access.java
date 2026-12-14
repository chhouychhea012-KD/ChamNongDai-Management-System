package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import java.security.Principal;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class Access {
    public static final Set<String> FINANCIAL_READ_PERMISSIONS =
            Set.of("gift.read.all", "report.read", "report.export");

    private static final Set<String> FINANCE_ROLES = Set.of("OWNER", "MANAGER", "FINANCE");
    private static final Set<String> DELEGATED_READERS = Set.of("VIEWER", "FAMILY_MEMBER");

    private final Store db;

    public Access(Store db) {
        this.db = db;
    }

    public Map<String, Object> user(Principal principal) {
        if (principal == null) throw new AccessDeniedException("Sign in required");
        var users = db.rows("""
                SELECT id,email,display_name,role,timezone,date_style,number_style,large_text,high_contrast,reduced_motion FROM app_user
                WHERE email=? AND enabled AND lifecycle='ACTIVE'
                """, principal.getName());
        if (users.isEmpty()) throw new AccessDeniedException("Account disabled");
        return users.getFirst();
    }

    public long id(Principal principal) {
        return ((Number) user(principal).get("id")).longValue();
    }

    public String eventRole(long event, long user) {
        var rows = db.rows("""
                SELECT CASE WHEN w.owner_id=? THEN 'OWNER' ELSE m.role END AS role
                FROM wedding w
                LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=?
                WHERE w.id=? AND EXISTS (
                    SELECT 1 FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE'
                )
                """, user, user, event, user);
        if (rows.isEmpty() || rows.getFirst().get("role") == null) {
            throw new AccessDeniedException("Event access denied");
        }
        return (String) rows.getFirst().get("role");
    }

    public void checkCeremonyModule(long event,String module) {
        if (!db.exists("""
            SELECT id FROM wedding WHERE id=? AND
            ((?='seating' AND show_seating) OR (?='invitations' AND show_invitations))
            """,event,module,module)) throw new AccessDeniedException("Event access denied");
    }

    public String require(long event, long user, String... roles) {
        String role = eventRole(event, user);
        if (!Arrays.asList(roles).contains(role)) {
            throw new AccessDeniedException("Permission denied");
        }
        return role;
    }

    public Set<String> financialReadPermissions(long event, long user) {
        String role = eventRole(event, user);
        if (FINANCE_ROLES.contains(role)) return FINANCIAL_READ_PERMISSIONS;
        if (!DELEGATED_READERS.contains(role)) return Set.of();

        return db.rows("""
                SELECT g.permission FROM event_read_assignment a
                JOIN event_read_role r ON r.event_id=a.event_id AND r.id=a.role_id AND r.active
                JOIN event_read_grant g ON g.role_id=r.id
                WHERE a.event_id=? AND a.user_id=?
                """, event, user).stream()
                .map(row -> (String) row.get("permission"))
                .filter(FINANCIAL_READ_PERMISSIONS::contains)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean permitted(long event, long user, String key) {
        return key != null && FINANCIAL_READ_PERMISSIONS.contains(key)
                && financialReadPermissions(event, user).contains(key);
    }

    public void permission(long event, long user, String key) {
        if (!permitted(event, user, key)) throw new AccessDeniedException("Permission denied");
    }

    public void admin(Principal principal, boolean superOnly) {
        Object role = user(principal).get("role");
        boolean allowed = "SUPER_ADMIN".equals(role) || (!superOnly && "ADMIN".equals(role));
        if (!allowed) throw new AccessDeniedException("Administration denied");
    }
}
