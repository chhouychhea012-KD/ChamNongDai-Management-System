package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class PaperIntakeTest {
    @Autowired Store db;
    @Autowired PaperIntakeService paper;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;

    @Test void reviewDoesNotPostAndPaperReplayCannotDuplicateReceipt() {
        String key=UUID.randomUUID().toString();
        String reviewEmail="paper-review-"+key+"@example.test";
        long owner=user("paper-"+key+"@example.test");
        long reviewer=user(reviewEmail);
        long event=weddings.create(owner,"Rehearsal","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,reviewEmail,"FINANCE");
        long guest=weddings.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        weddings.attest(event,owner,true,true,"Printed record book available");
        for(String state:List.of("PREPARING","READY","ACTIVE")) weddings.transition(event,owner,state);
        var line=new PaperIntakeService.Entry("B-145",guest,"50","100000","Basket","4000");
        long id=paper.submit(event,owner,line);
        assertEquals(id,paper.submit(event,owner,line));
        assertThrows(IllegalArgumentException.class,()->paper.review(event,owner,id,"APPROVED",null,"Self"));
        assertThrows(IllegalArgumentException.class,()->weddings.transition(event,owner,"RECONCILING"));
        paper.review(event,reviewer,id,"APPROVED",null,"Compared paper and active gift book");
        assertFalse(db.exists("SELECT id FROM gift WHERE event_id=?",event));
        assertThrows(IllegalArgumentException.class,()->paper.post(event,owner,id));
        long station=((Number)db.one("SELECT id FROM station WHERE event_id=?",event).get("id")).longValue();
        finance.open(event,owner,station,"0","0");
        long gift=paper.post(event,owner,id);
        assertEquals(gift,paper.post(event,owner,id));
        long duplicate=paper.submit(event,owner,new PaperIntakeService.Entry("B-146",guest,"50","100000","Basket","4000"));
        paper.review(event,reviewer,duplicate,"DUPLICATE",gift,"Duplicate paper copy");
        assertThrows(IllegalArgumentException.class,()->paper.post(event,owner,duplicate));
        assertTrue(db.exists("SELECT event_id FROM event_financial_totals WHERE event_id=? AND usd=50 AND khr=100000 AND equivalent=75",event));
        assertEquals(1,((Number)db.one("SELECT count(*) AS n FROM gift WHERE event_id=?",event).get("n")).intValue());
    }

    private long user(String email) {
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES('Paper fixture',?,'locked-fixture','CLIENT',now())",email);
    }
}
