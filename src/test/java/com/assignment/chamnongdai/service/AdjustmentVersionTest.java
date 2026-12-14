package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class AdjustmentVersionTest {
    @Autowired Store db; @Autowired FinanceService finance; @Autowired AccountService accounts; @Autowired WeddingService weddings;
    @Autowired PrivateImageService images;
    private long user(String name){
        long id=accounts.register(name,UUID.randomUUID()+"@example.test","LocalTestPassword123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);return id;
    }
    private long number(String query,Object... args){return ((Number)db.one(query,args).get("v")).longValue();}
    private FinanceService.Proposal proposal(String kind,String amount,long gift){
        return new FinanceService.Proposal(kind,amount,"DECREASE","Counted original",UUID.randomUUID(),
                "Envelope count sheet",null,gift,null,null);
    }
    @Test void staleApprovalsAndAtomicRevisionsConserveReservedCash() throws Exception{
        long owner=user("Lead"),cashier=user("Cashier"),reviewer=user("Reviewer");
        long event=weddings.create(owner,"Adjustment versions","A","B","Hall",LocalDate.now(),"4000");
        weddings.member(event,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",cashier).get("email"),"CASHIER");
        weddings.member(event,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",reviewer).get("email"),"FINANCE");
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Counted both drawers");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long station=number("SELECT min(id) v FROM station WHERE event_id=?",event);
        long shift=finance.open(event,cashier,station,"0","0");
        long guest=weddings.guest(event,owner,null,"Giver",null,"SHARED",null,1,false);
        long gift=finance.record(event,cashier,guest,UUID.randomUUID().toString(),"20","4000","0","0",null,"","","","");
        long usd=number("SELECT id v FROM payment WHERE gift_id=? AND currency='USD'",gift);
        long khr=number("SELECT id v FROM payment WHERE gift_id=? AND currency='KHR'",gift);
        var first=proposal("REFUND","10",gift);
        long original=finance.requestAdjustment(event,cashier,usd,first);
        assertEquals(original,finance.requestAdjustment(event,cashier,usd,first));
        assertEquals(20,number("SELECT target_net v FROM adjustment WHERE id=?",original));
        assertThrows(AccessDeniedException.class,()->finance.reviseAdjustment(event,owner,original,"Take over",proposal("REFUND","2",gift)));
        assertThrows(AccessDeniedException.class,()->finance.cancelOutstanding(event,owner,original,"Take over"));
        assertThrows(AccessDeniedException.class,()->finance.reviewAdjustment(event,cashier,original,true,"Self"));
        long other=finance.requestAdjustment(event,cashier,khr,proposal("CORRECTION","1000",gift));
        finance.reviewAdjustment(event,owner,other,true,"Counted KHR");
        assertTrue(assertThrows(IllegalArgumentException.class,()->finance.reviewAdjustment(event,owner,original,true,"Looked at old gift"))
                .getMessage().contains("target has changed"));
        assertThrows(IllegalArgumentException.class,()->finance.reviseAdjustment(event,cashier,original,"Too much",proposal("REFUND","21",gift)));
        assertEquals("PENDING",db.one("SELECT status FROM adjustment WHERE id=?",original).get("status"));
        assertThrows(IllegalArgumentException.class,()->finance.handover(event,cashier,"USD","11","Treasurer"));
        var updated=proposal("REFUND","12",gift);
        long replacement=finance.reviseAdjustment(event,cashier,original,"Refreshed count",updated);
        assertEquals(replacement,finance.reviseAdjustment(event,cashier,original,"Refreshed count",updated));
        assertThrows(IllegalArgumentException.class,()->finance.reviseAdjustment(event,cashier,original,"Refreshed count",proposal("REFUND","9",gift)));
        assertThrows(IllegalArgumentException.class,()->finance.reviewAdjustment(event,owner,original,true,"Review cancelled"));
        assertEquals(original,number("SELECT replaces_id v FROM adjustment WHERE id=?",replacement));
        assertEquals(cashier,number("SELECT withdrawn_by v FROM adjustment WHERE id=?",original));
        assertEquals(2,number("SELECT target_gift_version v FROM adjustment WHERE id=?",replacement));
        assertEquals(number("SELECT target_posting v FROM adjustment WHERE id=?",original),number("SELECT target_posting v FROM adjustment WHERE id=?",replacement));
        assertThrows(IllegalArgumentException.class,()->finance.handover(event,cashier,"USD","9","Treasurer"));
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var one=pool.submit(()->finance.reviewAdjustment(event,owner,replacement,true,"Verified new count"));
            var two=pool.submit(()->finance.reviewAdjustment(event,owner,replacement,true,"Verified new count"));
            one.get();two.get();
        }
        assertEquals(0,number("SELECT count(*) v FROM ledger_entry WHERE adjustment_id=?",replacement));
        assertThrows(IllegalArgumentException.class,()->finance.cancelOutstanding(event,cashier,replacement,"Too late"));
        finance.executeRefund(event,cashier,replacement,"Signed return");
        finance.executeRefund(event,cashier,replacement,"Signed return");
        assertEquals(1,number("SELECT count(*) v FROM ledger_entry WHERE adjustment_id=?",replacement));
        assertEquals(8,number("SELECT expected_usd v FROM cashier_shift_balance WHERE id=?",shift));
        long cancelled=finance.requestAdjustment(event,cashier,usd,proposal("CORRECTION","1",gift));
        finance.cancelOutstanding(event,cashier,cancelled,"Original entry was accurate");
        finance.cancelOutstanding(event,cashier,cancelled,"Original entry was accurate");
        assertEquals(0,number("SELECT count(*) v FROM ledger_entry WHERE adjustment_id IN (?,?)",original,cancelled));

        var pixels=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(pixels,"png",bytes);
        var image=new org.springframework.mock.web.MockMultipartFile("file","evidence.png","image/png",bytes.toByteArray());
        UUID attachment=images.upload(event,owner,"PAYMENT",usd,"Signed count sheet",image);
        var documented=new FinanceService.Proposal("CORRECTION","1","DECREASE","Confirmed amount",UUID.randomUUID(),"Count sheet",attachment,gift,null,null);
        assertThrows(IllegalArgumentException.class,()->finance.requestAdjustment(event,owner,khr,documented));
        assertThrows(AccessDeniedException.class,()->finance.requestAdjustment(event,cashier,usd,documented));
        long documentedRequest=finance.requestAdjustment(event,owner,usd,documented);
        assertThrows(IllegalArgumentException.class,()->images.remove(event,owner,"PAYMENT",usd,attachment));
        assertThrows(IllegalArgumentException.class,()->finance.reviewAdjustment(event,owner,documentedRequest,true,"Self"));
        assertThrows(IllegalArgumentException.class,()->finance.cancelOutstanding(event,owner,documentedRequest,gift+1,"Wrong gift"));
        finance.reviewAdjustment(event,reviewer,documentedRequest,true,"Verified receipt and evidence");
        assertEquals(attachment,db.one("SELECT evidence_image FROM adjustment WHERE id=?",documentedRequest).get("evidence_image"));
        assertEquals(1,number("SELECT count(*) v FROM ledger_entry WHERE adjustment_id=?",documentedRequest));
    }
}
