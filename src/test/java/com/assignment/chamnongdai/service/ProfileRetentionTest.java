package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"APP_CLOSED_PROFILE_DAYS=0","APP_CLOSED_PROFILE_POLICY=test-policy"})
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ProfileRetentionTest {
    @Autowired ProfileRetention retention;
    @Autowired IdentityService identity;
    @Autowired AccountService accounts;
    @Autowired PlatformService platform;
    @Autowired Store db;

    @Test void onlyAnEligibleClosedClientCanBeRedactedWithExplicitApproval() {
        String password="RetentionFixture123!";
        long user=accounts.create("Closed client",UUID.randomUUID()+"@example.test",password,"CLIENT");
        long admin=accounts.create("Reviewer",UUID.randomUUID()+"@example.test",password,"SUPER_ADMIN");
        db.update("UPDATE app_user SET phone='012345',name_km='សុខ',postal_address='Address' WHERE id=?",user);
        assertThrows(AccessDeniedException.class,()->retention.review(user));
        assertThrows(IllegalArgumentException.class,()->retention.redact(admin,user,true));
        identity.close(user,password,true);
        assertThrows(IllegalArgumentException.class,()->retention.redact(admin,user,false));
        var held=new ProfileRetention(db,platform,7,"test-policy");
        assertThrows(IllegalArgumentException.class,()->held.redact(admin,user,true));
        retention.redact(admin,user,true);
        retention.redact(admin,user,true);
        assertTrue(db.exists("""
            SELECT id FROM app_user WHERE id=? AND phone IS NULL AND postal_address IS NULL AND name_km IS NULL
               AND email LIKE 'closed-%@account.invalid' AND NOT enabled AND lifecycle='DEACTIVATED'
            """,user));
        assertTrue(db.exists("SELECT user_id FROM profile_redaction WHERE user_id=? AND reviewer=? AND policy_version='test-policy'",user,admin));
        assertTrue(db.exists("SELECT id FROM audit_log WHERE actor_id=? AND action='ACCOUNT_CLOSED'",user));
        assertThrows(DataIntegrityViolationException.class,()->db.update("UPDATE app_user SET enabled=true WHERE id=?",user));
    }
}
