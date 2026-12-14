package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class SettlementScenarioTest {
    @Autowired Store db;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired BankService bank;
    @Autowired PlatformService platform;

    record Fixture(long event,long owner,long reviewer,long station,long guest) {}
    Fixture fixture() {
        String suffix=UUID.randomUUID().toString();
        long owner=user("owner-"+suffix);
        String name="reviewer-"+suffix;
        long reviewer=user(name);
        long event=weddings.create(owner,"Settlement check","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,name+"@example.test","FINANCE");
        long guest=weddings.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        weddings.attest(event,owner,true,true,"Confirmed backup rehearsal and statement procedure");
        for(String state:List.of("PREPARING","READY","ACTIVE")) weddings.transition(event,owner,state);
        return new Fixture(event,owner,reviewer,id("SELECT id FROM station WHERE event_id=?",event),guest);
    }
    long user(String name) {
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES(?,?,'locked-fixture','CLIENT',now())",name,name+"@example.test");
    }
    long id(String sql,Object... args) {return ((Number)db.one(sql,args).get("id")).longValue();}
    long cash(Fixture f,String amount) {
        long g=finance.record(f.event,f.owner,f.guest,UUID.randomUUID().toString(),amount,"0","0","0",null,null,null,null,null);
        return id("SELECT id FROM payment WHERE gift_id=?",g);
    }
    void complete(Fixture f) {
        weddings.transition(f.event,f.owner,"RECONCILING");
        weddings.reviewFinalReport(f.event,f.reviewer);
        weddings.transition(f.event,f.owner,"COMPLETED");
    }

    @Test void cancellationRetainsItsReasonAndMaintenancePermitsActiveCashRecording() {
        var fixture=fixture();
        long draft=weddings.create(fixture.owner,"Cancelled rehearsal","A","B","Hall",LocalDate.now(),"4000");
        assertThrows(IllegalArgumentException.class,()->weddings.transition(draft,fixture.owner,"CANCELLED",""));
        weddings.transition(draft,fixture.owner,"CANCELLED","Venue cancelled");
        assertTrue(db.exists("SELECT id FROM wedding WHERE id=? AND status='CANCELLED' AND cancellation_reason='Venue cancelled'",draft));
        assertTrue(db.exists("SELECT id FROM audit_log WHERE event_id=? AND actor_id=? AND detail LIKE '%Venue cancelled%'",draft,fixture.owner));
        long admin=db.insert("INSERT INTO app_user(display_name,email,password_hash,role) VALUES('Operations',?,'locked-fixture','SUPER_ADMIN')",UUID.randomUUID()+"@example.test");
        var now=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        long window=platform.scheduleWindow(admin,now.minusMinutes(1),now.plusMinutes(3),"Maintenance","ថែទាំ",true,true);
        try {
            assertNotNull(platform.maintenanceNotice());
            finance.open(fixture.event,fixture.owner,fixture.station,"0","0");
            long payment=cash(fixture,"3");
            assertTrue(db.exists("SELECT id FROM ledger_entry WHERE event_id=? AND payment_id=? AND currency='USD' AND amount=3",fixture.event,payment));
            assertThrows(IllegalArgumentException.class,()->weddings.transition(fixture.event,fixture.owner,"CANCELLED","Has funds"));
            weddings.transition(fixture.event,fixture.owner,"RECONCILING");
            assertThrows(IllegalArgumentException.class,()->cash(fixture,"1"));
            assertThrows(IllegalArgumentException.class,()->weddings.transition(fixture.event,fixture.owner,"COMPLETED"));
        } finally {
            platform.cancelWindow(admin,window,true);
        }
    }
    @Test
    @EnabledIfEnvironmentVariable(named="RUN_DISPOSABLE_FAULT_TESTS",matches="true")
    void ledgerAndFinancialAuditFailureRollbackAndPermitSameKeyRetry() {
        Fixture f = fixture();
        long shift = finance.open(f.event, f.owner, f.station, "0", "0");
        String key = UUID.randomUUID().toString();
        java.util.function.LongSupplier submit = () -> finance.record(f.event, f.owner, f.guest,
                key, "25", "0", "0", "0", null, null, null, null, null);
        // Each constraint applies only to this test event in the runner's temporary cluster.
        for (String table : List.of("ledger_entry", "audit_log")) {
            String name = "test_rollback_" + f.event;
            db.update("ALTER TABLE " + table + " ADD CONSTRAINT " + name
                    + " CHECK (event_id <> " + f.event + ") NOT VALID");
            try {
                assertThrows(DataIntegrityViolationException.class, submit::getAsLong);
                for (String child : List.of("gift", "payment", "ledger_entry")) {
                    assertFalse(db.exists("SELECT id FROM " + child + " WHERE event_id=?", f.event));
                }
                assertTrue(db.exists("SELECT id FROM cashier_shift_balance WHERE id=? AND expected_usd=0", shift));
            } finally {
                db.update("ALTER TABLE " + table + " DROP CONSTRAINT " + name);
            }
        }
        long gift = submit.getAsLong();
        assertEquals(gift, submit.getAsLong());
        assertTrue(db.exists("SELECT event_id FROM ledger_entry WHERE event_id=? GROUP BY event_id HAVING count(*)=1 AND sum(amount)=25", f.event));
        assertTrue(db.exists("SELECT id FROM cashier_shift_balance WHERE id=? AND expected_usd=25", shift));
        assertThrows(DataIntegrityViolationException.class, () -> db.update("DELETE FROM gift WHERE id=?", gift));
        assertTrue(db.exists("SELECT id FROM gift WHERE id=?", gift));
    }
    @Test void zeroGiftsCanCompleteAfterIndependentReview() {
        Fixture f=fixture();complete(f);
        assertTrue(db.exists("SELECT id FROM event_final_report WHERE event_id=? AND usd=0 AND khr=0",f.event));
    }
    @Test void correctionChangesRecordedCashWithoutARefund() {
        Fixture f=fixture();
        long shift=finance.open(f.event,f.owner,f.station,"0","0");
        long payment=cash(f,"100");
        finance.requestAdjustment(f.event,f.owner,payment,"CORRECTION","50","DECREASE","Envelope held fifty");
        long adjustment=id("SELECT id FROM adjustment WHERE payment_id=?",payment);
        finance.reviewAdjustment(f.event,f.reviewer,adjustment,true,"Independent recount");
        assertTrue(db.exists("SELECT id FROM cashier_shift_balance WHERE id=? AND expected_usd=50",shift));
        assertTrue(db.exists("SELECT event_id FROM event_financial_totals WHERE event_id=? AND usd=50",f.event));
        assertFalse(db.exists("SELECT id FROM adjustment WHERE payment_id=? AND kind='REFUND'",payment));
    }
    @Test void reviewedHandoverRefundAndOppositeCurrencyVariancesKeepOriginalAmounts() {
        Fixture f=fixture();
        long shift=finance.open(f.event,f.owner,f.station,"100","0");
        long payment=cash(f,"2000");
        finance.handover(f.event,f.owner,"USD","500","Family custodian");
        long hand=id("SELECT id FROM handover WHERE shift_id=?",shift);
        finance.reviewHandover(f.event,f.reviewer,hand,false);
        finance.reviewHandover(f.event,f.reviewer,hand,false);
        assertTrue(db.exists("SELECT id FROM cashier_shift_balance WHERE id=? AND expected_usd=2100",shift));
        finance.handover(f.event,f.owner,"USD","500","Second witnessed receipt");
        hand=id("SELECT id FROM handover WHERE shift_id=? AND status='PENDING'",shift);
        finance.reviewHandover(f.event,f.reviewer,hand,true);
        finance.reviewHandover(f.event,f.reviewer,hand,true);
        finance.requestAdjustment(f.event,f.owner,payment,"REFUND","50","DECREASE","Authorized return");
        long adjustment=id("SELECT id FROM adjustment WHERE payment_id=?",payment);
        finance.reviewAdjustment(f.event,f.reviewer,adjustment,true,"Approved after comparison");
        finance.executeRefund(f.event,f.owner,adjustment,"signed-return");
        assertTrue(db.exists("SELECT id FROM cashier_shift_balance WHERE id=? AND expected_usd=1550",shift));
        finance.close(f.event,f.owner,"1540","40000","Short USD and extra KHR counted separately");
        assertTrue(db.exists("SELECT id FROM cashier_shift WHERE id=? AND status='REVIEW' AND variance_usd=-10 AND variance_khr=40000",shift));
        finance.reviewShift(f.event,f.reviewer,shift,true,"Independent count confirms both lines");
        complete(f);
    }
    @Test void parallelReviewAndOversizedSimultaneousRefundsAreSerialized() throws Exception {
        Fixture f=fixture();
        long account=bank.register(f.event,f.owner,"Fixture institution","acct-"+UUID.randomUUID(),"USD");
        bank.verifyAccount(f.event,f.reviewer,account);
        long gift=finance.record(f.event,f.owner,f.guest,UUID.randomUUID().toString(),"0","0","100","0","BANK","bank-txn",null,null,null,account,null);
        long payment=id("SELECT id FROM payment WHERE gift_id=?",gift);
        bank.statement(f.event,f.reviewer,account,"bank-txn","100",LocalDate.now());
        runPair(()->{finance.verify(f.event,f.reviewer,payment,true,"Exact match");return true;});
        assertEquals(1,id("SELECT count(*) AS id FROM ledger_entry WHERE payment_id=?",payment));
        var reservations=runPair(()->{
            try {finance.requestAdjustment(f.event,f.owner,payment,"REFUND","70","DECREASE","Return",UUID.randomUUID());return true;}
            catch(DataIntegrityViolationException | IllegalArgumentException expected){return false;}
        });
        assertEquals(1,reservations.stream().filter(Boolean.TRUE::equals).count());
        assertTrue(db.exists("SELECT id FROM adjustment WHERE payment_id=? AND status='PENDING' AND delta=-70",payment));
    }
    List<Boolean> runPair(Callable<Boolean> work) throws Exception {
        var ready=new CyclicBarrier(2);
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            Callable<Boolean> synchronizedWork=()->{ready.await(10,TimeUnit.SECONDS);return work.call();};
            var first=pool.submit(synchronizedWork);var second=pool.submit(synchronizedWork);
            return List.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS));
        }
    }
}
