package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ReadinessWorkflowTest {
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired ReadinessBoard board;
    @Autowired Store db;
    private long account() {return accounts.register("Fixture",UUID.randomUUID()+"@example.test","ReadinessFixture123!");}
    private long event(long owner) {return weddings.create(owner,"Review","Bride","Groom","Venue",LocalDate.now(),"4000");}

    @Test void missingCheckCreatesOneScopedDatedTask() {
        long owner=account(),staff=account(),outside=account(),event=event(owner);
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'CASHIER')",event,staff);
        LocalDate due=LocalDate.now().plusDays(1);
        board.assign(event,owner,"backup",staff,due);
        board.assign(event,owner,"backup",staff,due);
        var rows=db.rows("SELECT * FROM plan_task WHERE event_id=? AND readiness_check='backup'",event);
        assertEquals(1,rows.size());
        assertEquals(staff,rows.getFirst().get("assignee"));
        assertEquals(java.sql.Date.valueOf(due),rows.getFirst().get("due_date"));
        assertTrue(db.exists("SELECT id FROM user_notice WHERE event_id=? AND recipient=?",event,staff));
        assertThrows(IllegalArgumentException.class,()->board.assign(event,owner,"backup",owner,due));
        assertThrows(IllegalArgumentException.class,()->board.assign(event,owner,"details",staff,due));
        assertThrows(AccessDeniedException.class,()->board.assign(event,staff,"verification",staff,due));
        assertThrows(AccessDeniedException.class,()->board.assign(event,owner,"verification",outside,due));
        assertThrows(AccessDeniedException.class,()->board.overview(event,outside,1));
    }

    @Test void recordsHistoricalGateResultsAlongsideActivationReason() {
        long owner=account(),reviewer=account(),event=event(owner);
        weddings.attest(event,owner,true,false,"Recorded partial rehearsal");
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'FINANCE')",event,reviewer);
        weddings.attest(event,owner,true,true,"Completed rehearsal");
        weddings.transition(event,owner,"PREPARING");
        weddings.transition(event,owner,"READY");
        weddings.transition(event,owner,"ACTIVE","Rehearsal signed off at the venue");
        var history=(List<?>)board.overview(event,owner,1).get("checkHistory");
        assertEquals(4,history.size());
        var newest=(Map<?,?>)history.getFirst();
        assertEquals("ACTIVE",newest.get("review_kind"));
        assertEquals("Rehearsal signed off at the venue",newest.get("evidence"));
        assertEquals("backup,details,owner,reviewer,staffing,station,verification",newest.get("passed_checks"));
        assertEquals(1,((Number)newest.get("checklist_version")).intValue());
        var oldest=(Map<?,?>)history.getLast();
        assertFalse(oldest.get("passed_checks").toString().contains("reviewer"));
        assertFalse(oldest.get("passed_checks").toString().contains("verification"));
        assertThrows(IllegalArgumentException.class,()->board.assign(event,owner,"backup",owner,LocalDate.now()));
    }

    @Test void changingReadyEventDetailsRequiresReadinessReviewAgain() {
        long owner=account(),reviewer=account(),event=event(owner);
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'FINANCE')", event, reviewer);
        weddings.attest(event,owner,true,true,"Backup and staffing reviewed");
        weddings.transition(event,owner,"PREPARING");
        weddings.transition(event,owner,"READY");
        weddings.edit(event,owner,"New venue","Bride","Groom","Second hall",LocalDate.now(),"4000");
        assertEquals("PREPARING",db.one("SELECT status FROM wedding WHERE id=?",event).get("status"));
        assertThrows(IllegalArgumentException.class,()->weddings.transition(event,owner,"ACTIVE"));
        weddings.transition(event,owner,"READY");
        weddings.transition(event,owner,"ACTIVE");
    }

    @Test void grandfatheredActiveEventKeepsItsOlderEvidence() {
        long owner=account(),event=event(owner);
        db.update("UPDATE wedding SET status='ACTIVE' WHERE id=?",event);
        weddings.audit(event,owner,"WEDDING_STATUS","DRAFT -> ACTIVE");
        var history=(List<?>)board.overview(event,owner,1).get("checkHistory");
        assertEquals("LEGACY_ACTIVE",((Map<?,?>)history.getFirst()).get("review_kind"));
        assertNull(((Map<?,?>)history.getFirst()).get("checklist_version"));
        assertEquals("ACTIVE",db.one("SELECT status FROM wedding WHERE id=?",event).get("status"));
    }
}
