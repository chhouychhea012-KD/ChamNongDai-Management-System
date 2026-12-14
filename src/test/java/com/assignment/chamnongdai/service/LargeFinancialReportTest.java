package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_LARGE_REPORT_TEST",matches="true")
@Transactional
class LargeFinancialReportTest {
    @Autowired Store db;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired GiftBookService book;

    @Test void tenThousandGuestsAndTwentyThousandGifts(){
        long owner=accounts.register("Report fixture",UUID.randomUUID()+"@example.test","LocalTestPassword123!");
        long event=weddings.create(owner,"Large report","A","B","Hall",LocalDate.now(),"4000");
        // Bulk insert synthetic legacy records to measure the full report read independently of capture speed.
        db.update("""
                INSERT INTO guest(event_id,name,side) SELECT ?,concat('Guest ',n),'SHARED'
                FROM generate_series(1,10000) n
                """,event);
        db.update("""
                INSERT INTO gift(event_id,guest_id,giver_name,side,created_by,request_key)
                SELECT g.event_id,g.id,g.name,g.side,?,gen_random_uuid() FROM guest g
                CROSS JOIN generate_series(1,2) n WHERE g.event_id=?
                """,owner,event);
        db.update("""
                INSERT INTO payment(event_id,gift_id,method,currency,amount,fx,status,reference,verified_by)
                SELECT event_id,id,'BANK','USD',1.25,4000,'CONFIRMED',concat('Large-',id),?
                FROM gift WHERE event_id=?
                """,owner,event);
        db.update("""
                INSERT INTO ledger_entry(event_id,payment_id,currency,amount,fx,kind)
                SELECT event_id,id,currency,amount,fx,'RECEIPT' FROM payment WHERE event_id=?
                """,event);
        long start=System.nanoTime();
        var result=book.report(event);
        long elapsed=(System.nanoTime()-start)/1_000_000;
        assertEquals(20000,result.gifts().size());
        assertEquals(0,new BigDecimal("25000").compareTo((BigDecimal)result.totals().get("usd")));
        assertTrue(result.gifts().stream().allMatch(g->"CONFIRMED".equals(g.get("financial_status"))));
        System.out.println("AT-043 full financial report: 10000 guests, 20000 gifts, USD 25000, "+elapsed+" ms");
        var lookupTimes=new long[40];
        for(int index=0;index<lookupTimes.length;index++) {
            String name="Guest "+(9001+index*19);
            var search=new GuestSearch(name,"",null,"ACTIVE","NAME");
            long lookupStarted=System.nanoTime();
            var matches=search.records(db,event,true,51,0);
            lookupTimes[index]=(System.nanoTime()-lookupStarted)/1_000_000;
            assertEquals(1,matches.size());
            assertEquals(name,matches.getFirst().get("name"));
        }
        java.util.Arrays.sort(lookupTimes);
        System.out.println("Guest lookup: 10000 guests, 40 distinct name searches, median "
                +lookupTimes[19]+" ms, p95 "+lookupTimes[37]+" ms");
    }
}
