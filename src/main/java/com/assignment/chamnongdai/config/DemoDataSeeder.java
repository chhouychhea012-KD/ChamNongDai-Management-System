package com.assignment.chamnongdai.config;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import com.assignment.chamnongdai.service.WeddingService;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Optional local demo accounts; never enabled by the default profile. */
@Component
@Profile("demo")
@Order(1)
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final String EVENT_NAME = "ChamNongDai Demo Wedding";
    private static final List<String> TEAM_ROLES = List.of("MANAGER", "FINANCE", "CASHIER", "RECEPTION", "VIEWER", "FAMILY_MEMBER");

    private final Store db;
    private final AccountService accounts;
    private final WeddingService weddings;
    private final String password;

    public DemoDataSeeder(Store db, AccountService accounts, WeddingService weddings,
                          @Value("${app.demo.password}") String password) {
        this.db = db;
        this.accounts = accounts;
        this.weddings = weddings;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Serialize concurrent demo startups within the same database transaction.
        db.rows("SELECT pg_advisory_xact_lock(20261207, 1)");
        var users = new LinkedHashMap<String, Long>();
        users.put("superadmin", account("Demo Super Admin", "superadmin", "SUPER_ADMIN"));
        users.put("admin", account("Demo Admin", "admin", "ADMIN"));
        users.put("client", account("Demo Client", "client", "CLIENT"));
        users.put("owner", account("Demo Wedding Owner", "owner", "CLIENT"));
        for (String role : TEAM_ROLES) {
            String username = role.toLowerCase(java.util.Locale.ROOT);
            users.put(username, account("Demo " + role, username, "CLIENT"));
        }

        long owner = users.get("owner");
        var existing = db.rows("SELECT id FROM wedding WHERE owner_id=? AND name=? ORDER BY id", owner, EVENT_NAME);
        if (existing.isEmpty()) {
            long event = weddings.create(owner, EVENT_NAME, "Demo Bride", "Demo Groom",
                    "Demo reception hall", LocalDate.now().plusDays(30), "4000");
            for (String role : TEAM_ROLES) {
                weddings.member(event, owner, email(role.toLowerCase(java.util.Locale.ROOT)), role);
            }
            weddings.transition(event, owner, "PREPARING");
            weddings.attest(event,owner,true,true,"Synthetic demo procedures");
            weddings.transition(event, owner, "READY");
            weddings.transition(event, owner, "ACTIVE");
            log.info("Created demo wedding {} with all event roles", event);
        }
        log.info("Demo seed complete. Existing accounts and wedding settings were preserved. See docs/DEMO-USERS.md for logins.");
    }

    private long account(String name, String username, String role) {
        String email = email(username);
        var existing = db.rows("SELECT id,role FROM app_user WHERE email=?", email);
        if (!existing.isEmpty()) {
            var user = existing.getFirst();
            if (!role.equals(user.get("role"))) {
                throw new IllegalStateException("Demo email already has a different platform role: " + email);
            }
            return ((Number) user.get("id")).longValue();
        }
        long id=accounts.create(name,email,password,role);
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);
        return id;
    }

    private static String email(String username) {
        return username + "@example.test";
    }
}
