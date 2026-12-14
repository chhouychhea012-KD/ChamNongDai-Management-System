package com.assignment.chamnongdai.config;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.bootstrap.email=", "app.bootstrap.password=", "app.demo.password=DemoPassword123!"
})
@ActiveProfiles("demo")
@EnabledIfEnvironmentVariable(named = "RUN_DEMO_SEED_TESTS", matches = "true")
@Transactional
class DemoDataSeederTest {
    @Autowired DemoDataSeeder seeder;
    @Autowired Store db;
    @Autowired Access access;
    @Autowired UserDetailsService users;
    @Autowired PasswordEncoder encoder;

    @Test
    void allRolesCanAuthenticateAndRerunsPreserveChanges() {
        var roles = Map.of(
                "superadmin", "SUPER_ADMIN", "admin", "ADMIN", "client", "CLIENT",
                "owner", "CLIENT", "manager", "CLIENT", "finance", "CLIENT",
                "cashier", "CLIENT", "reception", "CLIENT", "viewer", "CLIENT", "family_member", "CLIENT");
        for (var entry : roles.entrySet()) {
            var user = users.loadUserByUsername(entry.getKey() + "@example.test");
            assertTrue(user.isEnabled());
            assertTrue(encoder.matches("DemoPassword123!", user.getPassword()));
            assertTrue(user.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_" + entry.getValue())));
        }

        long owner = id("owner");
        long event = ((Number) db.one("SELECT id FROM wedding WHERE owner_id=? AND name=?",
                owner, "ChamNongDai Demo Wedding").get("id")).longValue();
        assertEquals("ACTIVE", db.one("SELECT status FROM wedding WHERE id=?", event).get("status"));
        assertEquals("OWNER", access.eventRole(event, owner));
        for (String role : new String[]{"MANAGER", "FINANCE", "CASHIER", "RECEPTION", "VIEWER", "FAMILY_MEMBER"}) {
            assertEquals(role, access.eventRole(event, id(role.toLowerCase(java.util.Locale.ROOT))));
        }
        for (String username : new String[]{"superadmin", "admin", "client"}) {
            assertThrows(AccessDeniedException.class, () -> access.eventRole(event, id(username)));
        }
        assertThrows(AccessDeniedException.class, () -> access.require(event, id("reception"),
                "OWNER", "MANAGER", "FINANCE", "VIEWER"));
        assertTrue(db.exists("SELECT id FROM station WHERE event_id=? AND name='Main reception'", event));

        var before = counts();
        String replacement = encoder.encode("ChangedDemoPassword123!");
        db.update("UPDATE app_user SET password_hash=?,enabled=false WHERE email='viewer@example.test'", replacement);
        db.update("UPDATE event_member SET role='VIEWER' WHERE event_id=? AND user_id=?", event, id("manager"));
        db.update("UPDATE wedding SET status='RECONCILING' WHERE id=?", event);

        seeder.run(new DefaultApplicationArguments(new String[0]));
        assertEquals(before, counts());
        var viewer = users.loadUserByUsername("viewer@example.test");
        assertEquals(replacement, viewer.getPassword());
        assertFalse(viewer.isEnabled());
        assertEquals("VIEWER", access.eventRole(event, id("manager")));
        assertEquals("RECONCILING", db.one("SELECT status FROM wedding WHERE id=?", event).get("status"));
    }

    @Test
    void conflictingRoleIsNotElevated() {
        db.update("UPDATE app_user SET role='CLIENT' WHERE email='superadmin@example.test'");
        assertThrows(IllegalStateException.class, () -> seeder.run(new DefaultApplicationArguments(new String[0])));
        assertEquals("CLIENT", db.one("SELECT role FROM app_user WHERE email='superadmin@example.test'").get("role"));
    }

    private long id(String username) {
        return ((Number) db.one("SELECT id FROM app_user WHERE email=?", username + "@example.test").get("id")).longValue();
    }

    private Map<String, Object> counts() {
        return db.one("SELECT (SELECT count(*) FROM app_user) AS users, "
                + "(SELECT count(*) FROM wedding) AS weddings, "
                + "(SELECT count(*) FROM event_member) AS members, "
                + "(SELECT count(*) FROM station) AS stations, "
                + "(SELECT count(*) FROM audit_log) AS audits");
    }
}
