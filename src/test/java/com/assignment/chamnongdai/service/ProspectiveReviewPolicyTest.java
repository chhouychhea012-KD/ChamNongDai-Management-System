package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ProspectiveReviewPolicyTest {
    @Autowired Store db; @Autowired AccountService accounts; @Autowired WeddingService weddings;
    @Autowired FinanceService finance; @Autowired BankService bank; @Autowired GiftIdentityService identities;
    @Autowired CustodyService custody; @Autowired PaperIntakeService paper; @Autowired ReviewChanges changes;
    @Autowired EventDecisionPolicy policies; @Autowired ReviewDetailService details;

    long user(String name){
        long id=accounts.register(name,UUID.randomUUID()+"@example.test","FixturePass123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);return id;
    }
    long number(String sql,Object... args){return ((Number)db.one(sql,args).get("n")).longValue();}
    void member(long e,long owner,long user,String role){
        weddings.member(e,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",user).get("email"),role);
    }
    long adjust(long e,long cashier,long payment,String type,String amount){
        return finance.requestAdjustment(e,cashier,payment,new FinanceService.Proposal(type,amount,"DECREASE","Counted evidence",UUID.randomUUID(),null,null,null,null,null));
    }
    void twoPass(Runnable first,Runnable second,String query,Object arg,String before,String after){
        first.run();assertEquals(before,db.one(query,arg).get("state"));
        second.run();assertEquals(after,db.one(query,arg).get("state"));
    }

    @Test void canonicalMutationsWaitForTheLastEligibleVoteAcrossAllTwelveDomains(){
        long owner=user("Owner"),cashier=user("Cashier"),first=user("First finance"),second=user("Second manager"),other=user("Other manager");
        long e=weddings.create(owner,"Ordered approval rehearsal","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,cashier,"CASHIER");member(e,owner,first,"FINANCE");member(e,owner,second,"MANAGER");member(e,owner,other,"MANAGER");
        for(String type:EventDecisionPolicy.TYPES)policies.configure(e,owner,type,"SEQUENTIAL",type.equals("ACTIVATION")?List.of(second,owner):List.of(first,second));
        assertThrows(AccessDeniedException.class,()->policies.configure(e,second,"PAYMENT","DOMAIN",List.of()));
        assertThrows(IllegalArgumentException.class,()->policies.configure(e,owner,"FINALIZATION","SEQUENTIAL",List.of(owner)));
        long account=bank.register(e,owner,"Bank","94000099","USD");bank.verifyAccount(e,first,account);
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,other,true,true,"Backup and receipt checked");
        weddings.transition(e,other,"READY");
        twoPass(()->weddings.transition(e,second,"ACTIVE"),()->weddings.transition(e,owner,"ACTIVE"),
                "SELECT status state FROM wedding WHERE id=?",e,"READY","ACTIVE");
        long station=number("SELECT min(id) n FROM station WHERE event_id=?",e);
        long shift=finance.open(e,cashier,station,"0","0");
        long guest=weddings.guest(e,owner,null,"Guest",null,"SHARED",null,1,false);
        long gift=finance.record(e,cashier,guest,UUID.randomUUID().toString(),"15","0","10","0","BANK","deposit","","","",account,null);
        long wire=number("SELECT id n FROM payment WHERE gift_id=? AND method='BANK'",gift),cash=number("SELECT id n FROM payment WHERE gift_id=? AND method='CASH'",gift);
        assertThrows(IllegalArgumentException.class,()->finance.verify(e,first,wire,true,"No real statement"));
        bank.statement(e,first,account,"deposit","10",LocalDate.now());
        assertThrows(AccessDeniedException.class,()->finance.verify(e,second,wire,true,"Out of order"));
        policies.configure(e,owner,"PAYMENT","DOMAIN",List.of());
        finance.verify(e,first,wire,true,"Statement confirmed");finance.verify(e,first,wire,true,"Statement confirmed");
        assertEquals(0,number("SELECT count(*) n FROM ledger_entry WHERE payment_id=?",wire));
        assertThrows(AccessDeniedException.class,()->finance.verify(e,other,wire,true,"Substitute"));
        finance.verify(e,second,wire,true,"Independently confirmed");
        assertEquals(1,number("SELECT count(*) n FROM ledger_entry WHERE payment_id=?",wire));
        long identity=identities.request(e,cashier,new GiftIdentityService.Request(gift,0,UUID.randomUUID(),"Correct giver","SHARED",null,"Original voucher"));
        twoPass(()->identities.decide(e,first,identity,true,"First"),()->identities.decide(e,second,identity,true,"Second"),
                "SELECT status state FROM gift_identity_request WHERE id=?",identity,"PENDING","APPROVED");
        long correction=adjust(e,cashier,wire,"CORRECTION","1");
        twoPass(()->finance.reviewAdjustment(e,first,correction,true,"First"),()->finance.reviewAdjustment(e,second,correction,true,"Second"),
                "SELECT status state FROM adjustment WHERE id=?",correction,"PENDING","APPROVED");
        long reversal=adjust(e,cashier,wire,"VOID","9");
        twoPass(()->finance.reviewAdjustment(e,first,reversal,true,"First"),()->finance.reviewAdjustment(e,second,reversal,true,"Second"),
                "SELECT status state FROM adjustment WHERE id=?",reversal,"PENDING","APPROVED");
        long refund=adjust(e,cashier,cash,"REFUND","3");
        twoPass(()->finance.reviewAdjustment(e,first,refund,true,"First"),()->finance.reviewAdjustment(e,second,refund,true,"Second"),
                "SELECT status state FROM adjustment WHERE id=?",refund,"PENDING","AUTHORIZED");
        assertEquals(0,number("SELECT count(*) n FROM ledger_entry WHERE adjustment_id=?",refund));
        finance.executeRefund(e,cashier,refund,"Witnessed return");
        finance.handover(e,cashier,"USD","1","Reception witness");long handover=number("SELECT id n FROM handover WHERE event_id=?",e);
        twoPass(()->custody.review(e,first,handover,true),()->custody.review(e,second,handover,true),
                "SELECT status state FROM handover WHERE id=?",handover,"PENDING","CONFIRMED");
        long slip=paper.submit(e,cashier,new PaperIntakeService.Entry("PAPER-1",guest,"2","0",null,"4000"));
        twoPass(()->paper.review(e,first,slip,"APPROVED",null,"First"),()->paper.review(e,second,slip,"APPROVED",null,"Second"),
                "SELECT state FROM paper_intake WHERE id=?",slip,"PENDING","APPROVED");
        paper.post(e,cashier,slip);
        long lateGift=finance.record(e,cashier,guest,UUID.randomUUID().toString(),"0","0","5","0","BANK","late","","","",account,null);
        long late=number("SELECT id n FROM payment WHERE gift_id=?",lateGift);
        bank.statement(e,first,account,"late","5",LocalDate.now());finance.verify(e,first,late,true,"New policy");
        finance.close(e,cashier,"12","0","Count shortage");
        twoPass(()->finance.reviewShift(e,first,shift,true,"First count"),()->finance.reviewShift(e,second,shift,true,"Second count"),
                "SELECT status state FROM cashier_shift WHERE id=?",shift,"REVIEW","CLOSED");
        long shift2=finance.open(e,cashier,station,"0","0");
        finance.recoverShift(e,other,shift2,"0","0","Absent teller","Safe");
        long recovery=number("SELECT id n FROM shift_recovery WHERE shift_id=?",shift2);
        twoPass(()->finance.decideRecovery(e,first,recovery,true,"First"),()->finance.decideRecovery(e,second,recovery,true,"Second"),
                "SELECT status state FROM shift_recovery WHERE id=?",recovery,"PENDING","APPROVED");
        weddings.transition(e,owner,"RECONCILING");
        weddings.reviewFinalReport(e,first);
        assertEquals(0,number("SELECT count(*) n FROM event_final_report WHERE event_id=?",e));
        weddings.reviewFinalReport(e,second);weddings.transition(e,owner,"COMPLETED");
        finance.requestAmendment(e,owner,late,"DECREASE","1","Correct bank receipt");
        long amendment=number("SELECT id n FROM adjustment WHERE event_id=? AND prior_report_id IS NOT NULL",e);
        twoPass(()->finance.decideAmendment(e,first,amendment,true,"First"),()->finance.decideAmendment(e,second,amendment,true,"Second"),
                "SELECT status state FROM adjustment WHERE id=?",amendment,"PENDING","APPROVED");
        assertEquals(2,number("SELECT count(*) n FROM event_final_report WHERE event_id=?",e));
        assertEquals(12,number("SELECT count(DISTINCT kind) n FROM event_decision_target WHERE event_id=? AND mode='SEQUENTIAL'",e));
        assertEquals(24,number("SELECT count(*) n FROM event_decision_target t JOIN event_decision_vote v ON v.target_id=t.id WHERE t.event_id=? AND t.mode='SEQUENTIAL'",e));
        assertTrue(db.exists("SELECT id FROM event_decision_target WHERE event_id=? AND kind='IDENTITY' AND prior->>'giver_name'='Guest' AND proposal->>'giver'='Correct giver'",e));
        assertTrue(db.exists("SELECT t.id FROM event_decision_target t JOIN event_decision_vote v ON v.target_id=t.id WHERE t.event_id=? AND t.kind='PAYMENT' AND v.evidence_key IS NOT NULL",e));
        assertFalse(((List<?>)details.detail(e,owner,"FINALIZATION",(long)weddings.finalTarget(e).get("id")).get("versions")).isEmpty());
    }

    @Test void concurrentParallelVotesCloseOnceAndMissingReviewersCanOnlyReturnTheProposal(){
        long owner=user("Owner"),first=user("Finance a"),second=user("Finance b"),cashier=user("Maker");
        long e=weddings.create(owner,"Parallel paper","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,cashier,"CASHIER");member(e,owner,first,"FINANCE");member(e,owner,second,"FINANCE");
        policies.configure(e,owner,"PAPER","PARALLEL",List.of(first,second));
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Readiness confirmed");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");
        long guest=weddings.guest(e,owner,null,"Guest",null,"SHARED",null,1,false);
        long slip=paper.submit(e,cashier,new PaperIntakeService.Entry("FIRST",guest,"1","0",null,"4000"));
        CompletableFuture.allOf(CompletableFuture.runAsync(()->paper.review(e,first,slip,"APPROVED",null,"First")),
                CompletableFuture.runAsync(()->paper.review(e,second,slip,"APPROVED",null,"Second"))).join();
        assertEquals("APPROVED",db.one("SELECT state FROM paper_intake WHERE id=?",slip).get("state"));
        long blocked=paper.submit(e,cashier,new PaperIntakeService.Entry("BLOCKED",guest,"1","0",null,"4000"));
        paper.review(e,first,blocked,"APPROVED",null,"Examined");
        db.update("UPDATE app_user SET enabled=false WHERE id=?",second);
        assertThrows(IllegalArgumentException.class,()->paper.review(e,owner,blocked,"APPROVED",null,"Skip reviewer"));
        changes.request(e,owner,"PAPER",blocked,"Assigned reviewer unavailable");
        assertEquals("REJECTED",db.one("SELECT state FROM paper_intake WHERE id=?",blocked).get("state"));
        assertTrue(db.exists("SELECT target_id FROM event_decision_return r JOIN event_decision_target t ON t.id=r.target_id WHERE t.event_id=? AND t.source_id=?",e,blocked));
        assertThrows(IllegalArgumentException.class,()->paper.submit(e,cashier,new PaperIntakeService.Entry("STILL BLOCKED",guest,"1","0",null,"4000")));
        assertFalse(db.exists("SELECT id FROM paper_intake WHERE event_id=? AND paper_code='STILL BLOCKED'",e));
        assertEquals(0,number("SELECT count(*) n FROM ledger_entry WHERE event_id=?",e));
    }
}
