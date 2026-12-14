package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"app.notice-mail.poll-ms=3600000","app.notifications.poll-ms=3600000"})
@EnabledIfEnvironmentVariable(named="RUN_DISPOSABLE_FAULT_TESTS",matches="true")
class NoticeRecoveryTest {
    @Autowired Store db;
    @Autowired TransactionTemplate transactions;
    @Autowired PlatformService platform;
    @Autowired NotificationService outbox;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired BankService bank;
    @TempDir Path inbox;

    @Test void inboxCountAndPageArePrivateAcrossReadAndArchiveTransitions() {
        long actor = account("CLIENT", UUID.randomUUID()+"@example.test");
        long other = account("CLIENT", UUID.randomUUID()+"@example.test");
        db.update("INSERT INTO user_notice(recipient,message,source_key) SELECT ?, 'Fixture', 'n-'||i FROM generate_series(1,32) i",actor);
        var first = outbox.inbox(actor,1,false);
        long id = (long)first.getFirst().get("id");
        assertEquals(31,first.size());
        assertEquals(2,outbox.inbox(actor,2,false).size());
        assertEquals(32,outbox.unreadCount(actor));
        assertTrue(outbox.inbox(other,1,false).isEmpty());
        assertThrows(IllegalArgumentException.class,()->outbox.update(id,other,"READ"));
        outbox.update(id,actor,"READ");
        assertEquals(31,outbox.unreadCount(actor));
        outbox.update(id,actor,"UNREAD");
        outbox.update(id,actor,"ARCHIVE");
        assertEquals(31,outbox.unreadCount(actor));
        assertEquals(id,outbox.inbox(actor,1,true).getFirst().get("id"));
        outbox.update(id,actor,"RESTORE");
        assertEquals(32,outbox.unreadCount(actor));
    }

    private long account(String role,String email) {
        long id=accounts.create(role,email,"LocalTestPassword123!",role);
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);
        return id;
    }

    @Test void quietHoursDeferMailAndOptingOutKeepsSecurityNoticesInTheInbox() {
        long user=account("CLIENT",UUID.randomUUID()+"@example.test");
        var worker=new NoticeDeliveryService(db,new AccountMail(mailEnvironment()),platform,transactions);
        db.update("UPDATE app_user SET timezone='Asia/Phnom_Penh' WHERE id=?",user);
        var local=java.time.LocalTime.now(java.time.ZoneId.of("Asia/Phnom_Penh")).withNano(0);
        worker.save(user,true,local.minusHours(1),local.plusHours(1));
        long notice=db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Private content','quiet')",user);
        long job=(long)db.one("SELECT id FROM notice_delivery WHERE notice_id=?",notice).get("id");
        worker.deliver();
        assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=0",job));
        worker.save(user,true,null,null);
        until(worker,job,"SENT");
        worker.save(user,false,null,null);
        accounts.passwordNotice(user);
        assertTrue(db.exists("SELECT id FROM user_notice WHERE recipient=? AND source_key LIKE 'password-change-%'",user));
        assertFalse((Boolean)worker.preferences(user).get("email_enabled"));
    }

    @Test void calendarNoticesAreDeduplicatedAndExternalPreviewsAreLocalized() throws Exception {
        String address = UUID.randomUUID()+"@example.test";
        long owner = account("CLIENT",address);
        long event = weddings.create(owner,"Private ceremony","A","B","Venue",LocalDate.now(),"4000");
        db.update("UPDATE wedding SET status='PREPARING',event_date=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date+1 WHERE id=?",event);
        db.insert("""
            INSERT INTO plan_task(event_id,title,assignee,due_date,priority,created_by)
            VALUES(?,'Private task',?,(now() AT TIME ZONE 'Asia/Phnom_Penh')::date,'NORMAL',?)
            """,event,owner,owner);
        outbox.remindUpcoming();
        outbox.remindUpcoming();
        assertEquals(2,db.rows("SELECT id FROM user_notice WHERE recipient=? AND event_id=?",owner,event).size());
        weddings.attest(event,owner,false,false,"Unresolved backup and bank procedure");
        outbox.deliver();
        assertTrue(db.exists("SELECT id FROM user_notice WHERE recipient=? AND event_id=? AND source_key LIKE 'readiness-%'",owner,event));
        String address2=UUID.randomUUID()+"@example.test";
        long invited=account("CLIENT",address2);
        long invitation=db.insert("""
            INSERT INTO staff_invitation(event_id,email,role,digest,expires_at,issued_by)
            VALUES(?,?,'CASHIER',repeat('0',32)||replace(gen_random_uuid()::text,'-',''),now()+interval '1 day',?)
            """,event,address2,owner);
        assertTrue(db.exists("SELECT id FROM user_notice WHERE recipient=? AND event_id IS NULL AND source_key=?",invited,"staff-invitation-"+invitation));
        var mail = new AccountMail(mailEnvironment());
        for (String language : java.util.List.of("en","km")) {
            var key = UUID.randomUUID();
            mail.sendInboxNotice(address,language,key);
            String message = Files.readString(inbox.resolve("notice-"+key+".txt"));
            assertTrue(message.contains("/notifications"));
            assertTrue(message.contains("km".equals(language) ? "ការជូនដំណឹង" : "New ChamNongDai notification"));
            assertFalse(message.contains("Private task"));
            assertFalse(message.contains("Private ceremony"));
        }
    }
    private String status(long id) {return (String)db.one("SELECT status FROM notice_delivery WHERE id=?",id).get("status");}
    private void due(long id){db.update("UPDATE notice_delivery SET next_attempt=now() WHERE id=?",id);}
    private void until(NoticeDeliveryService worker,long id,String expected) {
        for(int i=0;i<100 && !expected.equals(status(id));i++) worker.deliver();
        assertEquals(expected,status(id));
    }
    private class LocalFaults extends AccountMail {
        boolean enabled=true,failAfterAcceptance=false;
        UUID faultKey;
        int preDispatchFailures;
        LocalFaults(MockEnvironment env) {super(env);}
        @Override public boolean available(){return enabled && super.available();}
        @Override public void sendInboxNotice(String recipient,String locale,UUID key) {
            if(!key.equals(faultKey)) {super.sendInboxNotice(recipient,locale,key);return;}
            if(preDispatchFailures>0){preDispatchFailures--;throw new BeforeDispatchFailure();}
            super.sendInboxNotice(recipient,locale,key);
            if(failAfterAcceptance){failAfterAcceptance=false;throw new IllegalArgumentException("Fixture lost acknowledgment");}
        }
    }
    private MockEnvironment mailEnvironment() {
        var env=new MockEnvironment().withProperty("server.address","127.0.0.1").withProperty("APP_DEV_MAIL_DIR",inbox.toString());
        env.setActiveProfiles("demo");
        return env;
    }
    @Test void unavailableRecoveryAndRedeliveryPreserveOneNoticeAndTheConfirmedGift() throws Exception {
        String tag=UUID.randomUUID().toString(),recipient="notice-"+tag+"@example.test",reviewEmail="review-"+tag+"@example.test";
        long owner=account("CLIENT",recipient),reviewer=account("CLIENT",reviewEmail),admin=account("SUPER_ADMIN","ops-"+tag+"@example.test");
        var mail=new LocalFaults(mailEnvironment());
        var worker=new NoticeDeliveryService(db,mail,platform,transactions);
        worker.save(owner,true,null,null);
        mail.enabled=false;
        long event=weddings.create(owner,"Outbox recovery","A","B","Hall",LocalDate.now().plusMonths(1),"4000");
        weddings.member(event,owner,reviewEmail,"FINANCE");
        long receiving=bank.register(event,owner,"Fixture Bank",tag,"USD");
        bank.verifyAccount(event,reviewer,receiving);
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Rehearsal");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long guest=weddings.guest(event,owner,null,"Gift giver",null,"SHARED",null,1,false);
        finance.open(event,owner,(long)db.one("SELECT id FROM station WHERE event_id=?",event).get("id"),"0","0");
        String request=UUID.randomUUID().toString();
        long gift=finance.record(event,owner,guest,request,"2","0","3","0","BANK","notice-ref","","","",receiving,null);
        long payment=(long)db.one("SELECT id FROM payment WHERE gift_id=? AND status='PENDING'",gift).get("id");
        bank.statement(event,reviewer,receiving,"notice-ref","3",LocalDate.now());
        finance.verify(event,reviewer,payment,true,"Matched fixture statement");
        var ledger=db.rows("SELECT * FROM ledger_entry WHERE event_id=? ORDER BY id",event);
        assertEquals(2,ledger.size());
        assertEquals(0,new BigDecimal("5").compareTo((BigDecimal)db.one("SELECT sum(amount) AS total FROM ledger_entry WHERE event_id=? AND currency='USD'",event).get("total")));

        String source="payment-"+payment;
        outbox.deliver();
        var job=db.one("""
            SELECT d.id,d.notice_id,d.delivery_key FROM notice_delivery d JOIN user_notice n ON n.id=d.notice_id
            WHERE n.recipient=? AND n.source_key=?
            """,owner,source);
        long id=(long)job.get("id");
        mail.faultKey=(UUID)job.get("delivery_key");
        // Deliver the same durable business event a second time as if its acknowledgment were lost.
        db.update("UPDATE notice_outbox SET delivered_at=NULL WHERE recipient=? AND source_key=?",owner,source);
        outbox.deliver();worker.deliver();
        assertEquals("UNAVAILABLE",status(id));
        assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=0 AND finished_at IS NULL",id));
        mail.enabled=true;mail.preDispatchFailures=1;
        until(worker,id,"RETRY_WAIT");
        assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=1 AND next_attempt>now()",id));
        worker.deliver();
        assertEquals("RETRY_WAIT",status(id));

        due(id);mail.failAfterAcceptance=true;
        until(worker,id,"DEAD_LETTER");
        Path fixture=inbox.resolve("notice-"+job.get("delivery_key")+".txt");
        assertTrue(Files.readString(fixture).contains("Purpose: NOTICE"));
        assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=2 AND finished_at IS NOT NULL",id));
        assertThrows(AccessDeniedException.class,()->worker.retry(owner,id));
        worker.retry(admin,id);
        assertThrows(IllegalArgumentException.class,()->worker.retry(admin,id));
        try(var executor=Executors.newFixedThreadPool(2)) {
            var start=new CountDownLatch(1);
            var first=executor.submit(()->{start.await();worker.deliver();return null;});
            var second=executor.submit(()->{start.await();worker.deliver();return null;});
            start.countDown();first.get();second.get();
        }
        until(worker,id,"SENT");
        assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=3",id));
        // This recipient can also receive a separate payment decision. Each logical delivery owns its own file.
        try(var files=Files.list(inbox)) {
            for (Path path:files.toList()) {
                String fileName=path.getFileName().toString();
                assertTrue(fileName.startsWith("notice-") && fileName.endsWith(".txt"));
                UUID delivered=UUID.fromString(fileName.substring(7,fileName.length()-4));
                assertTrue(db.exists("SELECT id FROM notice_delivery WHERE delivery_key=?",delivered));
            }
        }
        assertTrue(Files.readString(fixture).startsWith("To: "+recipient+"\n"));
        assertEquals(1,db.rows("SELECT id FROM user_notice WHERE recipient=? AND source_key=?",owner,source).size());
        assertEquals(1,db.rows("SELECT id FROM notice_delivery WHERE notice_id=?",job.get("notice_id")).size());
        assertEquals(gift,finance.record(event,owner,guest,request,"2","0","3","0","BANK","notice-ref","","","",receiving,null));
        assertEquals(ledger,db.rows("SELECT * FROM ledger_entry WHERE event_id=? ORDER BY id",event));
    }

    @Test void lateAcknowledgmentCannotFinishASupersedingClaim() throws Exception {
        String recipient="lease-"+UUID.randomUUID()+"@example.test";
        long user=account("CLIENT",recipient),admin=account("SUPER_ADMIN","ops-"+UUID.randomUUID()+"@example.test");
        var firstStarted=new CountDownLatch(1);var firstReleased=new CountDownLatch(1);
        var nextStarted=new CountDownLatch(1);var nextReleased=new CountDownLatch(1);
        var attempts=new java.util.concurrent.atomic.AtomicInteger();
        var mail=new AccountMail(mailEnvironment()) {
            @Override public void sendInboxNotice(String address,String language,UUID key) {
                if(recipient.equals(address)) {
                    boolean first=attempts.incrementAndGet()==1;
                    (first?firstStarted:nextStarted).countDown();
                    try {assertTrue((first?firstReleased:nextReleased).await(15,TimeUnit.SECONDS));}
                    catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
                }
                super.sendInboxNotice(address,language,key);
            }
        };
        var worker=new NoticeDeliveryService(db,mail,platform,transactions);
        worker.save(user,true,null,null);
        long notice=db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Test notification','lease-test')",user);
        long job=(long)db.one("SELECT id FROM notice_delivery WHERE notice_id=?",notice).get("id");
        try(var pool=Executors.newFixedThreadPool(2)) {
            try {
                var original=pool.submit(()->runUntilClaimed(worker,firstStarted));
                assertTrue(firstStarted.await(15,TimeUnit.SECONDS));
                db.update("UPDATE notice_delivery SET started_at=now()-interval '11 minutes' WHERE id=?",job);
                worker.deliver();
                assertEquals("DEAD_LETTER",status(job));
                worker.retry(admin,job);
                var replacement=pool.submit(()->runUntilClaimed(worker,nextStarted));
                assertTrue(nextStarted.await(15,TimeUnit.SECONDS));
                firstReleased.countDown();original.get(15,TimeUnit.SECONDS);
                assertEquals("SENDING",status(job));
                nextReleased.countDown();replacement.get(15,TimeUnit.SECONDS);
                assertEquals("SENT",status(job));
                assertTrue(db.exists("SELECT id FROM notice_delivery WHERE id=? AND attempts=2 AND claim_key IS NULL",job));
            } finally {firstReleased.countDown();nextReleased.countDown();}
        }
    }
    private void runUntilClaimed(NoticeDeliveryService worker,CountDownLatch started) {
        for(int i=0;i<100 && started.getCount()>0;i++) worker.deliver();
    }
}
