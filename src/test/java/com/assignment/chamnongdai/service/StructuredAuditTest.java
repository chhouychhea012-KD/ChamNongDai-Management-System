package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class StructuredAuditTest {
    @Autowired EventAuditDirectory directory;
    @Autowired Store db; @Autowired AccountService accounts; @Autowired WeddingService wedding;
    @Autowired PlatformService platform; @Autowired AuditEvidence audit;

    long user(String name,String role){
        long id=accounts.create(name,UUID.randomUUID()+"@example.test","TestPassword123!",role);
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);return id;
    }
    long last(String action,long actor){
        return (long)db.one("SELECT max(id) id FROM audit_log WHERE actor_id=? AND action=?",actor,action).get("id");
    }

    @Test void authoredChangesShowWhitelistedValuesUtcAndCorrelationInTheCorrectTenant(){
        long owner=user("Owner","CLIENT"),cashier=user("Cashier","CLIENT"),another=user("Other","CLIENT");
        long admin=user("Supervisor","SUPER_ADMIN"),delegate=user("Analyst","ADMIN");
        long e=wedding.create(owner,"Audit","A","B","Hall",LocalDate.now(),"4000");
        UUID correlation=UUID.randomUUID();
        try(var ignored=MDC.putCloseable("requestId",correlation.toString())){
            wedding.member(e,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",cashier).get("email"),"RECEPTION");
            wedding.member(e,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",cashier).get("email"),"CASHIER");
            platform.status(admin,another,false,"token=DefinitelyPrivate123");
        }
        long changed=last("MEMBER_ROLE_CHANGED",owner), suspended=last("ACCOUNT_STATUS",admin);
        var event=audit.detail(e,owner,changed);
        assertEquals(Long.toString(cashier),event.get("target_id"));assertEquals("EVENT_MEMBER",event.get("target_type"));
        assertEquals("SUCCESS",event.get("outcome"));assertEquals(correlation,event.get("correlation_id"));
        assertTrue(event.get("issued_utc").toString().endsWith("Z"));
        assertEquals(List.of(Map.of("key","role","value","RECEPTION")),event.get("prior"));
        assertEquals(List.of(Map.of("key","role","value","CASHIER")),event.get("next"));
        assertThrows(ResponseStatusException.class,()->audit.detail(e,cashier,changed));
        assertThrows(ResponseStatusException.class,()->audit.detail(null,admin,changed));
        assertThrows(ResponseStatusException.class,()->audit.detail(e,owner,suspended));
        var details=audit.detail(null,admin,suspended);
        assertEquals("[redacted]",details.get("change_reason"));
        assertFalse(db.one("SELECT detail FROM audit_log WHERE id=?",suspended).get("detail").toString().contains("DefinitelyPrivate"));
        assertThrows(AccessDeniedException.class,()->audit.detail(null,delegate,suspended));
        platform.delegate(admin,delegate,"audit.read",true,"Assigned audit duty");
        var limited=audit.detail(null,delegate,suspended);assertEquals(false,limited.get("canSeeValues"));
        assertNull(limited.get("change_reason"));assertEquals(List.of(),limited.get("prior"));
        assertThrows(IllegalArgumentException.class,()->AuditTrail.record(db,e,owner,"INVALID","Metadata","EVENT",e,"SUCCESS",Map.of("password_hash","forbidden"),null,null));
        UUID target=UUID.randomUUID();
        AuditTrail.target(db,e,owner,"SCOPED_JOB_REVIEW","Maintenance review","JOB",target);
        var found=directory.page(e,owner,new AuditFilter("SCOPED_JOB_REVIEW",null,"SCOPED",target.toString(),null,null,null),1);
        assertEquals(1,found.rows().size());
        var different=directory.page(e,owner,new AuditFilter(null,null,null,UUID.randomUUID().toString(),null,null,null),1);
        assertTrue(different.rows().isEmpty());
        long unknown=db.insert("INSERT INTO audit_log(event_id,actor_id,action,detail,outcome) VALUES(?,?,'LEGACY_DEMO','Prior journal record',NULL)",e,owner);
        var legacy=audit.detail(e,owner,unknown);
        assertNull(legacy.get("target_id"));assertNull(legacy.get("outcome"));assertNull(legacy.get("correlation_id"));assertTrue(((List<?>)legacy.get("prior")).isEmpty());
    }

    @Autowired WorkspaceService workspaces;

    @Test void workspacePrivilegesCarryTheRequestAndOnlyScopedOperationalChanges(){
        long owner=user("Owner","CLIENT"),member=user("Member","CLIENT");
        long space=(long)db.one("SELECT id FROM workspace WHERE owner_id=? AND kind='PERSONAL'",owner).get("id");
        db.update("INSERT INTO workspace_member(workspace_id,user_id,role) VALUES(?,?,'MEMBER')",space,member);
        UUID http=UUID.randomUUID();
        try(var ignored=MDC.putCloseable("requestId",http.toString())){workspaces.member(space,owner,member,"MAKE_ADMIN");}
        var row=db.one("""
            SELECT correlation_id,outcome,target_id,before_state->>'role' previous,after_state->>'role' resulting
            FROM workspace_audit WHERE workspace_id=? AND actor_id=? AND action='MAKE_ADMIN'
            """,space,owner);
        assertEquals(http,row.get("correlation_id"));assertEquals(member,row.get("target_id"));assertEquals("SUCCESS",row.get("outcome"));
        assertEquals("MEMBER",row.get("previous"));assertEquals("ADMIN",row.get("resulting"));
    }

    @Test void timeBoundAnomalySignalsStayReadOnlyAndScoped(){
        long owner=user("Owner","CLIENT"),admin=user("Administrator","SUPER_ADMIN"),other=user("Other","CLIENT");
        long e=wedding.create(owner,"Audit reports","A","B","Hall",LocalDate.now(),"4000");
        db.update("INSERT INTO audit_log(actor_id,action,detail) SELECT ?,'LOGIN_FAILED','Rejected' FROM generate_series(1,5)",other);
        db.update("INSERT INTO audit_log(actor_id,action,detail,created_at) VALUES(?,'LOGIN_FAILED','Outside threshold',now()-interval '1 day')",other);
        db.update("INSERT INTO audit_log(event_id,actor_id,action,detail) SELECT ?,?,'REPORT_EXPORTED','{}' FROM generate_series(1,20)",e,owner);
        long before=(long)db.one("SELECT count(*) n FROM audit_log").get("n");
        assertTrue(audit.anomalies(null,admin).stream().anyMatch(r->"REPEATED_LOGIN_FAILURE".equals(r.get("signal")) && Long.valueOf(other).equals(r.get("actor_id")) && Long.valueOf(5).equals(r.get("occurrences"))));
        assertTrue(audit.anomalies(e,owner).stream().allMatch(r->"FREQUENT_EXPORTS".equals(r.get("signal"))));
        assertEquals(20L,audit.anomalies(e,owner).getFirst().get("occurrences"));
        assertThrows(AccessDeniedException.class,()->audit.anomalies(null,owner));
        assertEquals(before,db.one("SELECT count(*) n FROM audit_log").get("n"));
        assertEquals("DENIED",db.one("SELECT outcome FROM audit_log WHERE action='LOGIN_FAILED' AND actor_id=? LIMIT 1",other).get("outcome"));
    }
}
