package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ConcurrentVenueTest {
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired Store db;
    private long fixtureUser(String suffix,String name) {
        // Service-level load fixture. These users have no usable form-login password.
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES(?,?,'locked-fixture','CLIENT',now())",
                name,suffix+"@example.test");
    }
    @Test void thirtyConcurrentCashiersEachProduceOneReceiptAndBalancedShift() throws Exception {
        String suffix=UUID.randomUUID().toString();
        long owner=fixtureUser("load-owner-"+suffix,"Load owner");
        fixtureUser("load-review-"+suffix,"Load reviewer");
        long event=weddings.create(owner,"Load ceremony","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,"load-review-"+suffix+"@example.test","FINANCE");
        long guest=weddings.guest(event,owner,null,"Household",null,"SHARED",null,1,false);
        long[] actors=new long[30], stations=new long[30];
        for(int index=0;index<actors.length;index++) {
            String email="load-"+index+"-"+suffix;
            actors[index]=fixtureUser(email,"Cashier "+index);
            weddings.member(event,owner,email+"@example.test","CASHIER");
            weddings.station(event,owner,"Station "+index);
            stations[index]=((Number)db.one("SELECT id FROM station WHERE event_id=? AND name=?",event,"Station "+index).get("id")).longValue();
        }
        weddings.attest(event,owner,true,true,"Synthetic test rehearsal");
        for(String state:List.of("PREPARING","READY","ACTIVE")) weddings.transition(event,owner,state);
        for(int i=0;i<actors.length;i++) finance.open(event,actors[i],stations[i],"0","0");
        var barrier=new CyclicBarrier(actors.length);
        record PostingTime(long initial,long initialAndRetry) {}
        List<Future<PostingTime>> times=new ArrayList<>();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            for(long actor:actors) times.add(pool.submit(()->{
                barrier.await(20,TimeUnit.SECONDS);
                long start=System.nanoTime();
                String key=UUID.randomUUID().toString();
                long id=finance.record(event,actor,guest,key,"1","0","0","0","BANK","","","","");
                long initial=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
                assertEquals(id,finance.record(event,actor,guest,key,"1","0","0","0","BANK","","","",""));
                return new PostingTime(initial,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
            }));
            var elapsed=new ArrayList<Long>();
            var initial=new ArrayList<Long>();
            for(var result:times) {
                var sample=result.get(90,TimeUnit.SECONDS);
                initial.add(sample.initial());
                elapsed.add(sample.initialAndRetry());
            }
            Collections.sort(elapsed);
            Collections.sort(initial);
            System.out.printf("Initial gift commit: 30 concurrent cashiers; median %d ms, p95 %d ms%n",initial.get(14),initial.get(28));
            System.out.printf("Venue load: 30 concurrent cashiers, 30 posts plus 30 same-key retries; median %d ms, p95 %d ms%n",
                    elapsed.get(14),elapsed.get(28));
        }
        var rows=db.one("SELECT count(*) AS count,sum(amount) AS total FROM ledger_entry WHERE event_id=?",event);
        assertEquals(30,((Number)rows.get("count")).intValue());
        assertEquals(0,new BigDecimal("30").compareTo((BigDecimal)rows.get("total")));
        assertEquals(30,((Number)db.one("SELECT count(*) AS n FROM cashier_shift_balance WHERE event_id=? AND expected_usd=1",event).get("n")).intValue());
        for(long actor:actors) finance.close(event,actor,"1","0","");
        weddings.transition(event,owner,"RECONCILING");
        long reviewer=((Number)db.one("SELECT id FROM app_user WHERE email=?","load-review-"+suffix+"@example.test").get("id")).longValue();
        weddings.reviewFinalReport(event,reviewer);
        weddings.transition(event,owner,"COMPLETED");
    }
}
