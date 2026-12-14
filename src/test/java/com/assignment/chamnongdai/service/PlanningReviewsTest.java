package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class PlanningReviewsTest {
    @Autowired Store db;
    @Autowired PlanningService planning;
    @Autowired PlanningReviews reviews;
    @Autowired WeddingService weddings;

    private record Fixture(long event,long owner,long finance,long manager) {}
    private long account(String name) {
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES(?,?,'fixture','CLIENT',now())",
            name,name+"@example.test");
    }
    private Fixture fixture() {
        String suffix=UUID.randomUUID().toString();
        long owner=account("owner"+suffix), finance=account("finance"+suffix), manager=account("manager"+suffix);
        long event=weddings.create(owner,"Planning review","Bride","Groom","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,"finance"+suffix+"@example.test","FINANCE");
        weddings.member(event,owner,"manager"+suffix+"@example.test","MANAGER");
        return new Fixture(event,owner,finance,manager);
    }
    private long budget(Fixture f) {
        planning.budget(f.event,f.owner,new PlanningService.Allocation("Catering","40","USD","Test allocation",null,null));
        return (Long)db.one("SELECT id FROM budget_allocation WHERE event_id=? ORDER BY id DESC",f.event).get("id");
    }
    private String budgetStatus(long id) { return (String)db.one("SELECT status FROM budget_allocation WHERE id=?",id).get("status"); }

    @Test void sequenceSnapshotsSurvivePolicyChangesAndRetries() {
        var f=fixture();
        assertThrows(AccessDeniedException.class,()->reviews.configure(f.event,f.finance,"SINGLE",List.of()));
        assertThrows(IllegalArgumentException.class,()->reviews.configure(f.event,f.owner,"PARALLEL",List.of(f.finance,f.finance)));
        reviews.configure(f.event,f.owner,"SEQUENTIAL",List.of(f.manager,f.finance));
        long id=budget(f);
        reviews.configure(f.event,f.owner,"SINGLE",List.of());
        assertThrows(AccessDeniedException.class,()->planning.review(f.event,f.finance,"budget",id,true,null));
        assertThrows(AccessDeniedException.class,()->planning.review(f.event,f.owner,"budget",id,true,null));
        planning.review(f.event,f.manager,"budget",id,true,"First step");
        planning.review(f.event,f.manager,"budget",id,true,"First step");
        assertThrows(IllegalArgumentException.class,()->planning.review(f.event,f.manager,"budget",id,false,"Changed"));
        assertEquals("PENDING",budgetStatus(id));
        planning.review(f.event,f.finance,"budget",id,true,"Final step");
        planning.review(f.event,f.finance,"budget",id,true,"Final step");
        assertEquals("APPROVED",budgetStatus(id));
        assertEquals(2L,db.one("""
            SELECT count(*) AS count FROM planning_review_decision d JOIN planning_review_request r ON d.request_id=r.id
            WHERE r.budget_id=? AND r.mode='SEQUENTIAL'
            """,id).get("count"));
    }

    @Test void parallelExpensesUseDraftSubmissionTimeAndRollBackFailedFinalValidation() {
        var f=fixture();
        planning.expense(f.event,f.owner,new PlanningService.Expense(null,"Catering","Draft","USD","10",null,null,"DRAFT",null));
        long id=(Long)db.one("SELECT id FROM plan_expense WHERE event_id=?",f.event).get("id");
        assertFalse(db.exists("SELECT id FROM planning_review_request WHERE expense_id=?",id));
        reviews.configure(f.event,f.owner,"PARALLEL",List.of(f.manager,f.finance));
        planning.expenseState(f.event,f.owner,id,"PENDING");
        planning.review(f.event,f.finance,"expense",id,true,null);
        planning.budgetPolicy(f.event,f.owner,true);
        assertThrows(IllegalArgumentException.class,()->planning.review(f.event,f.manager,"expense",id,true,"No budget"));
        assertFalse(db.exists("""
            SELECT d.reviewer FROM planning_review_decision d JOIN planning_review_request r ON d.request_id=r.id
            WHERE r.expense_id=? AND d.reviewer=?
            """,id,f.manager));
        planning.budgetPolicy(f.event,f.owner,false);
        planning.review(f.event,f.manager,"expense",id,true,"Approved exceptional cost");
        assertTrue(db.exists("SELECT id FROM plan_expense WHERE id=? AND status='APPROVED'",id));
        assertFalse(db.exists("SELECT id FROM expense_payment WHERE expense_id=?",id));
    }

    @Test void unavailableReviewersCanBeWithdrawnAndResubmittedWithFreshAssignments() {
        var f=fixture();
        reviews.configure(f.event,f.owner,"SEQUENTIAL",List.of(f.manager,f.finance));
        long id=budget(f);
        planning.review(f.event,f.manager,"budget",id,true,"Agreed");
        db.update("UPDATE event_member SET role='VIEWER' WHERE event_id=? AND user_id=?",f.event,f.manager);
        assertThrows(IllegalArgumentException.class,()->planning.review(f.event,f.finance,"budget",id,true,null));
        assertThrows(AccessDeniedException.class,()->reviews.withdraw(f.event,f.finance,"budget",id,"Reassign"));
        reviews.withdraw(f.event,f.owner,"budget",id,"Reviewer no longer has review permission");
        assertEquals("REJECTED",budgetStatus(id));
        assertThrows(IllegalArgumentException.class,()->budget(f));
        reviews.configure(f.event,f.owner,"PARALLEL",List.of(f.owner));
        assertThrows(IllegalArgumentException.class,()->budget(f));
        reviews.configure(f.event,f.owner,"SINGLE",List.of());
        long replacement=budget(f);
        planning.review(f.event,f.finance,"budget",replacement,false,"Declined");
        assertEquals("REJECTED",budgetStatus(replacement));
        assertEquals(2L,db.one("SELECT count(*) AS count FROM budget_allocation WHERE event_id=?",f.event).get("count"));
    }

    @Test void concurrentParallelDecisionsFinalizeOnceAndLegacyRequestsRetainSingleReview() throws Exception {
        var f=fixture();
        long legacy=db.insert("""
            INSERT INTO budget_allocation(event_id,category,currency,amount,reason,requested_by)
            VALUES(?,'Venue','USD',20,'Existing pending revision',?)
            """,f.event,f.owner);
        reviews.configure(f.event,f.owner,"PARALLEL",List.of(f.finance,f.manager));
        planning.review(f.event,f.finance,"budget",legacy,true,null);
        assertEquals("APPROVED",budgetStatus(legacy));
        long id=budget(f);
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->{start.await(); planning.review(f.event,f.finance,"budget",id,true,null); return true;});
            var second=pool.submit(()->{start.await(); planning.review(f.event,f.manager,"budget",id,true,null); return true;});
            start.countDown();
            assertTrue(first.get(10,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(second.get(10,java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals("APPROVED",budgetStatus(id));
        assertEquals(1L,db.one("""
            SELECT count(*) AS count FROM audit_log WHERE event_id=? AND action='BUDGET_APPROVED' AND detail=?
            """,f.event,Long.toString(id)).get("count"));
        reviews.configure(f.event,f.owner,"SINGLE",List.of());
        db.update("UPDATE event_member SET role='VIEWER' WHERE event_id=?",f.event);
        assertThrows(IllegalArgumentException.class,()->budget(f));
    }
}
