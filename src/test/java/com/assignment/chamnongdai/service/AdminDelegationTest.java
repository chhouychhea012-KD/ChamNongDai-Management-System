package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class AdminDelegationTest {
    @Autowired AccountService accounts; @Autowired AdminDirectory directory; @Autowired PlatformService platform; @Autowired Store db;
    private long user(String role){return accounts.create("Directory fixture",UUID.randomUUID()+"@example.test","DirectoryFixture123!",role);}
    @Test void delegationsAreIndependentAndAudited() {
        long root=user("SUPER_ADMIN"),staff=user("ADMIN"),client=user("CLIENT");
        assertThrows(AccessDeniedException.class,()->platform.exportUsers(staff));
        assertThrows(AccessDeniedException.class,()->platform.delegate(staff,staff,"directory.export",true,"attempt"));
        assertThrows(AccessDeniedException.class,()->platform.delegate(root,client,"directory.export",true,"wrong scope"));
        assertThrows(AccessDeniedException.class,()->platform.delegate(root,staff,"*",true,"unknown key"));
        platform.delegate(root,staff,"directory.export",true,"Account reporting");
        assertFalse(platform.exportUsers(staff).isEmpty());
        assertThrows(AccessDeniedException.class,()->platform.auditTrail(staff,"",1));
        platform.delegate(root,staff,"audit.read",true,"Audit rotation");
        assertTrue(platform.auditTrail(staff,"",1).stream().allMatch(r->r.get("detail")==null));
        assertThrows(AccessDeniedException.class,()->platform.exportAudit(staff,""));
        platform.delegate(root,staff,"directory.export",false,"Rotation finished");
        assertThrows(AccessDeniedException.class,()->platform.exportUsers(staff));
        assertEquals(3,db.rows("SELECT id FROM admin_grant_change WHERE user_id=?",staff).size());
    }
    @Test void restrictSensitiveProfileAndRevokeRoleSessionsAndGrants() {
        long root=user("SUPER_ADMIN"),staff=user("ADMIN"),client=user("CLIENT");
        assertThrows(AccessDeniedException.class,()->directory.update(staff,client,"Name","","",""));
        platform.delegate(root,staff,"account.profile",true,"Support rotation");
        directory.update(staff,client,"Updated","ខ្មែរ","123","Address");
        var person=(Map<?,?>)directory.detail(staff,client,1).get("person");
        assertEquals("123",person.get("phone"));assertFalse(person.containsKey("password_hash"));
        assertThrows(AccessDeniedException.class,()->directory.detail(staff,root,1));
        assertThrows(AccessDeniedException.class,()->directory.role(staff,client,"ADMIN","No authority"));
        assertThrows(IllegalArgumentException.class,()->directory.role(root,client,"ADMIN","Awaiting verification"));
        var session=UUID.randomUUID();
        db.update("INSERT INTO account_session(session_key,user_id) VALUES(?,?)",session,staff);
        directory.role(root,staff,"CLIENT","End delegation");
        assertTrue(db.exists("SELECT session_key FROM account_session WHERE session_key=? AND revoked_at IS NOT NULL",session));
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",staff);
        directory.role(root,staff,"ADMIN","Return to service");
        assertFalse(platform.permitted(staff,"account.profile"));
        assertThrows(AccessDeniedException.class,()->directory.role(root,root,"CLIENT","Self demotion"));
    }
    @Test void maintenanceRequiresConfirmationAndExpiresFromDatabaseTime() {
        long root=user("SUPER_ADMIN"),staff=user("ADMIN");
        var now=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        assertThrows(AccessDeniedException.class,()->platform.scheduleWindow(staff,now,now.plusHours(1),"Test","សាកល្បង",true,true));
        assertThrows(IllegalArgumentException.class,()->platform.scheduleWindow(root,now,now.plusHours(1),"Test","សាកល្បង",true,false));
        long key=platform.scheduleWindow(root,now.minusMinutes(1),now.plusHours(1),"Test","សាកល្បង",true,true);
        assertEquals("Test",platform.maintenanceNotice().get("notice_en"));
        assertThrows(IllegalArgumentException.class,()->platform.scheduleWindow(root,now,now.plusDays(1),"Another","សាកល្បង",false,true));
        assertThrows(IllegalArgumentException.class,()->platform.cancelWindow(root,key,false));
        platform.cancelWindow(root,key,true);
        assertNull(platform.maintenanceNotice());
        long future=platform.scheduleWindow(root,now.plusDays(2),now.plusDays(3),"Test","សាកល្បង",false,true);
        assertNull(platform.maintenanceNotice());
        db.update("UPDATE maintenance_window SET starts_at=now()-interval '2 hours',ends_at=now()-interval '1 hour' WHERE id=?",future);
        assertNull(platform.maintenanceNotice());
    }
}
