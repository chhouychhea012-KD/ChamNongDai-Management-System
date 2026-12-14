package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="REPORT_PARITY_ONLY",matches="true")
class ReportParityFixtureTest {
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired Store db;

    @Test void prepareKnownPostedAmountsInTwoRealEventScopes() {
        String password=System.getenv("DEMO_PASSWORD");
        long owner=accounts.register("Report owner","parity-owner@example.test",password);
        accounts.register("Report finance","parity-finance@example.test",password);
        accounts.register("Report reception","parity-reception@example.test",password);
        db.update("UPDATE app_user SET verified_at=now() WHERE email IN ('parity-finance@example.test','parity-reception@example.test')");
        long other=event(owner,"Outside parity scope","5000");
        gift(other,owner,"Outside record","GROOM","91","5000");
        finance.close(other,owner,"91","5000","Counted");
        long target=event(owner,"AT-042 selected ceremony","4000");
        gift(target,owner,"សុភា Alpha","BRIDE","3.25","5000");
        gift(target,owner,"រតនា Beta","BRIDE","7.50","7000");
        gift(target,owner,"សុខា Delta","GROOM","13","8000");
        assertEquals(6L,db.one("SELECT count(*) AS count FROM ledger_entry WHERE event_id=?",target).get("count"));
        weddings.create(owner,"Unpopulated analytics ceremony","A","B","Hall",LocalDate.now().plusDays(9),"4000");
    }
    private long event(long owner,String name,String rate) {
        long event=weddings.create(owner,name,"Bride","Groom","Venue",LocalDate.now().plusDays(7),rate);
        weddings.member(event,owner,"parity-finance@example.test","FINANCE");
        weddings.member(event,owner,"parity-reception@example.test","RECEPTION");
        weddings.transition(event,owner,"PREPARING");
        weddings.attest(event,owner,true,true,"Synthetic fixture procedures");
        weddings.transition(event,owner,"READY");
        weddings.transition(event,owner,"ACTIVE");
        long station=(Long)db.one("SELECT id FROM station WHERE event_id=? ORDER BY id LIMIT 1",event).get("id");
        finance.open(event,owner,station,"0","0");
        return event;
    }
    private void gift(long event,long owner,String name,String side,String usd,String khr) {
        long guest=weddings.guest(event,owner,null,name,null,side,null,1,false);
        finance.record(event,owner,guest,UUID.randomUUID().toString(),usd,khr,"0","0","BANK","","","","");
    }
}
