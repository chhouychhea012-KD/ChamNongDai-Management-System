package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="APP_MANUAL_BILLING=true")
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class BillingWorkflowTest {
    @Autowired AccountService accounts; @Autowired BillingService billing; @Autowired PlatformService platform; @Autowired Store db;
    @Test void restrictCheckoutAndRecordOnlyVerifiedBillingRevenue() {
        String tag=UUID.randomUUID().toString();
        long owner=accounts.create("Owner","billing-"+tag+"@example.test","LocalTestPassword123!","CLIENT");
        long admin=accounts.create("Reviewer","admin-"+tag+"@example.test","LocalTestPassword123!","SUPER_ADMIN");
        long workspace=((Number)db.one("SELECT id FROM workspace WHERE owner_id=?",owner).get("id")).longValue();
        platform.plan(admin,"PRO","20","USD","MONTH",tag,1,1,1,0);
        long plan=((Number)db.one("SELECT id FROM plan_version WHERE details=?",tag).get("id")).longValue();
        platform.publishPlan(admin,plan,false);
        String code=tag.substring(0,12).toUpperCase();
        billing.promotion(admin,code,plan,25,LocalDate.now().plusMonths(1),1);
        UUID request=UUID.randomUUID();
        BigDecimal amount=new BigDecimal("15.00");
        assertThrows(AccessDeniedException.class,()->billing.checkout(workspace,admin,plan,code,request,amount,true));
        long invoice=billing.checkout(workspace,owner,plan,code,request,amount,true);
        assertThrows(AccessDeniedException.class,()->billing.invoiceDownloaded(workspace,admin,invoice));
        billing.invoiceDownloaded(workspace,owner,invoice);
        assertTrue(db.exists("""
                SELECT id FROM workspace_audit WHERE workspace_id=? AND target_id=? AND actor_id=? AND created_at IS NOT NULL
                AND action='INVOICE_DOWNLOADED' AND detail::jsonb->>'format'='PDF' AND detail::jsonb->>'rowCount'='1'
                AND detail::jsonb->'filters'->>'invoice'=?
                """,workspace,invoice,owner,Long.toString(invoice)));
        assertEquals(invoice,billing.checkout(workspace,owner,plan,code,request,amount,true));
        assertNull(billing.current(workspace,owner));
        assertThrows(IllegalArgumentException.class,()->billing.verify(admin,invoice,tag,"14.99","USD",true));
        billing.verify(admin,invoice,tag,"15","USD",true);
        assertThrows(IllegalArgumentException.class,()->billing.verify(admin,invoice,tag,"15","USD",true));
        assertEquals("ACTIVE",billing.current(workspace,owner).get("effective_status"));
        assertThrows(IllegalArgumentException.class,()->billing.quote(workspace,owner,plan,code));
        assertThrows(AccessDeniedException.class,()->billing.recordRefund(owner,invoice,tag+"-r","USD","4",true));
        assertThrows(IllegalArgumentException.class,()->billing.recordRefund(admin,invoice,tag+"-r","KHR","4",true));
        assertThrows(IllegalArgumentException.class,()->billing.recordRefund(admin,invoice,tag+"-r","USD","4",false));
        long refund = billing.recordRefund(admin,invoice,tag+"-r","USD","4",true);
        assertEquals(refund,billing.recordRefund(admin,invoice,tag+"-r","USD","4.00",true));
        assertThrows(IllegalArgumentException.class,()->billing.recordRefund(admin,invoice,tag+"-r","USD","5",true));
        assertThrows(IllegalArgumentException.class,()->billing.recordRefund(admin,invoice,tag+"-s","USD","12",true));
        assertTrue(db.exists("SELECT id FROM billing_refund WHERE id=? AND amount=4 AND verified_by=?",refund,admin));
        var revenue = (java.util.List<?>)billing.adminPage(admin).get("revenue");
        var usd = revenue.stream().map(r->(java.util.Map<?,?>)r).filter(r->"USD".equals(r.get("currency"))).findFirst().orElseThrow();
        assertEquals(0,((BigDecimal)usd.get("net")).compareTo(((BigDecimal)usd.get("total")).subtract((BigDecimal)usd.get("refunded"))));
        String insert="INSERT INTO wedding(workspace_id,owner_id,name,bride,groom,venue,event_date,fx) VALUES(?,?,'Fixture','A','B','Here',current_date,4000)";
        long event=db.insert(insert,workspace,owner);
        assertThrows(DataIntegrityViolationException.class,()->db.insert(insert,workspace,owner));
        db.insert("INSERT INTO guest(event_id,name,side) VALUES(?,'Guest','SHARED')",event);
        assertThrows(DataIntegrityViolationException.class,()->db.insert("INSERT INTO guest(event_id,name,side) VALUES(?,'Guest 2','SHARED')",event));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",event));
        assertTrue(db.exists("SELECT id FROM billing_payment WHERE invoice_id=? AND amount=15",invoice));
        platform.publishPlan(admin,plan,true);
    }
    @Test void trialIsTimeLimitedAndCanOnlyBeRedeemedOnce() {
        String tag=UUID.randomUUID().toString();
        long user=accounts.create("Owner","trial-"+tag+"@example.test","LocalTestPassword123!","CLIENT");
        long admin=accounts.create("Admin","trial-admin-"+tag+"@example.test","LocalTestPassword123!","SUPER_ADMIN");
        long space=((Number)db.one("SELECT id FROM workspace WHERE owner_id=?",user).get("id")).longValue();
        platform.plan(admin,"PERSONAL","1","USD","MONTH",tag,1,10,1,3,7,3);
        long plan=(long)db.one("SELECT id FROM plan_version WHERE details=?",tag).get("id");
        platform.publishPlan(admin,plan,false);
        var key=UUID.randomUUID();
        long invoice=billing.trial(space,user,plan,key,true);
        assertEquals(invoice,billing.trial(space,user,plan,key,true));
        assertEquals("TRIAL",billing.current(space,user).get("effective_status"));
        billing.cancel(space,user);
        assertEquals("CANCELLED",billing.current(space,user).get("effective_status"));
        assertThrows(IllegalArgumentException.class,()->billing.trial(space,user,plan,UUID.randomUUID(),true));
        billing.checkout(space,user,plan,"",UUID.randomUUID(),BigDecimal.ONE,true);
        db.update("UPDATE billing_invoice SET due_at=now()-interval '1 hour' WHERE workspace_id=? AND status='OPEN'",space);
        assertEquals("PAST_DUE",billing.current(space,user).get("effective_status"));
        platform.publishPlan(admin,plan,true);
    }
    @Test void schedulePreservesPaidTermAndConsentAndStartsFreeTermOnlyWhenDue() {
        String tag=UUID.randomUUID().toString();
        long owner=accounts.create("Owner",tag+"@example.test","LocalTestPassword123!","CLIENT");
        long admin=accounts.create("Reviewer","admin-"+tag+"@example.test","LocalTestPassword123!","SUPER_ADMIN");
        long space=(long)db.one("SELECT id FROM workspace WHERE owner_id=?",owner).get("id");
        platform.plan(admin,"PRO","10","USD","MONTH",tag,2,10,2,3);
        platform.plan(admin,"FREE","0","USD","MONTH",tag+"free",1,5,1,1);
        long paid=(long)db.one("SELECT id FROM plan_version WHERE details=?",tag).get("id");
        long free=(long)db.one("SELECT id FROM plan_version WHERE details=?",tag+"free").get("id");
        platform.publishPlan(admin,paid,false);platform.publishPlan(admin,free,false);
        long first=billing.checkout(space,owner,paid,"",UUID.randomUUID(),BigDecimal.TEN,true);
        billing.verify(admin,first,tag,"10","USD",true);
        var term=billing.paidTerm(space,owner);var key=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,()->billing.schedule(space,owner,free,"",key,BigDecimal.ZERO,false,first,term.ends()));
        assertThrows(IllegalArgumentException.class,()->billing.schedule(space,owner,free,"",key,BigDecimal.ZERO,true,first,term.ends().plusSeconds(1)));
        long change=billing.schedule(space,owner,free,"",key,BigDecimal.ZERO,true,first,term.ends());
        assertEquals(change,billing.schedule(space,owner,free,"",key,BigDecimal.ZERO,true,first,term.ends()));
        billing.applyDue(space);
        assertEquals(first,billing.current(space,owner).get("invoice_id"));
        assertEquals("SCHEDULED",billing.invoice(space,owner,change).get("status"));
        assertThrows(AccessDeniedException.class,()->billing.withdraw(space,admin,change));
        billing.withdraw(space,owner,change);assertEquals("VOID",billing.invoice(space,owner,change).get("status"));
        long retry=billing.schedule(space,owner,free,"",UUID.randomUUID(),BigDecimal.ZERO,true,first,term.ends());
        platform.publishPlan(admin,free,true);
        db.update("UPDATE billing_invoice SET effective_at=now()-interval '1 minute' WHERE id=?",retry);
        db.update("UPDATE workspace_subscription SET ends_at=now()-interval '1 minute' WHERE workspace_id=?",space);
        billing.applyDue(space);billing.applyDue(space);
        assertEquals("PAID",billing.invoice(space,owner,retry).get("status"));
        assertEquals(retry,billing.current(space,owner).get("invoice_id"));
        assertEquals(1,db.rows("SELECT id FROM billing_payment WHERE invoice_id IN (?,?,?)",first,change,retry).size());
        long second=billing.checkout(space,owner,paid,"",UUID.randomUUID(),BigDecimal.TEN,true);
        billing.verify(admin,second,tag+"-2","10","USD",true);
        var next=billing.paidTerm(space,owner);
        long renewal=billing.schedule(space,owner,paid,"",UUID.randomUUID(),BigDecimal.TEN,true,second,next.ends());
        assertThrows(IllegalArgumentException.class,()->billing.verify(admin,renewal,tag+"-3","10","USD",true));
        db.update("UPDATE billing_invoice SET effective_at=now()-interval '1 minute' WHERE id=?",renewal);
        db.update("UPDATE workspace_subscription SET ends_at=now()-interval '1 minute' WHERE workspace_id=?",space);
        billing.applyDue(space);
        assertEquals("OPEN",billing.invoice(space,owner,renewal).get("status"));
        assertFalse(db.exists("SELECT id FROM billing_payment WHERE invoice_id=?",renewal));
        billing.verify(admin,renewal,tag+"-3","10","USD",true);
        assertEquals(renewal,billing.current(space,owner).get("invoice_id"));
        assertEquals(tag+"-3",billing.invoice(space,owner,renewal).get("payment_reference"));
        platform.publishPlan(admin,paid,true);
    }
}

