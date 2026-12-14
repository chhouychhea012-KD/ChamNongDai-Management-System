package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
class ItemCustodyTest {
    @Autowired AccountService accounts; @Autowired WeddingService weddings; @Autowired FinanceService finance;
    @Autowired ItemInventoryService inventory; @Autowired ItemCustodyService custody; @Autowired Store db;

    private long user(String name){
        String email="custody-"+UUID.randomUUID()+"@example.test";
        long id=accounts.register(name,email,"LocalTestPassword123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);return id;
    }
    private String email(long id){return (String)db.one("SELECT email FROM app_user WHERE id=?",id).get("email");}
    private int count(String sql,Object... args){return ((Number)db.one(sql,args).get("n")).intValue();}
    private ItemCustodyService.Request transfer(long item,long receiver,String kind,int quantity){
        return new ItemCustodyService.Request(item,receiver,kind,quantity,"Counted with staff","Main desk",UUID.randomUUID());
    }

    @Test void reservationsAndRecipientAcknowledgmentConservePhysicalItems() throws Exception{
        long owner=user("Owner"),cashier=user("Cashier"),manager=user("Manager"),outsider=user("Other event");
        long event=weddings.create(owner,"Item handover","A","B","Hall",LocalDate.now(),"4000");
        weddings.member(event,owner,email(cashier),"CASHIER");weddings.member(event,owner,email(manager),"MANAGER");
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Physical count rehearsal");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long guest=weddings.guest(event,owner,null,"Giver",null,"SHARED",null,1,false);
        long gift=finance.record(event,cashier,guest,UUID.randomUUID().toString(),"0","0","0","0",null,"","","Bowl","");
        long item=(long)db.one("SELECT id FROM gift_item WHERE gift_id=?",gift).get("id");
        inventory.update(event,owner,new ItemInventoryService.Update(item,"Other",5,"","USD","STORED","Hall","","Five physical units"));
        int receipts=count("SELECT count(*) n FROM gift_receipt WHERE gift_id=?",gift);
        assertThrows(AccessDeniedException.class,()->custody.request(event,owner,transfer(item,outsider,"HANDOVER",1)));
        assertThrows(IllegalArgumentException.class,()->custody.request(event,cashier,transfer(item,cashier,"HANDOVER",1)));
        assertThrows(IllegalArgumentException.class,()->custody.request(event,manager,transfer(item,owner,"HANDOVER",1)));
        assertThrows(IllegalArgumentException.class,()->inventory.update(event,owner,
                new ItemInventoryService.Update(item,"Other",5,"","USD","HANDED_OVER","Office","Someone","Manual bypass")));
        var request=transfer(item,manager,"HANDOVER",3);
        long handover=custody.request(event,cashier,request);
        assertEquals(handover,custody.request(event,cashier,request));
        assertThrows(IllegalArgumentException.class,()->custody.request(event,cashier,new ItemCustodyService.Request(
                item,owner,"HANDOVER",3,request.reason(),request.location(),request.key())));
        assertThrows(IllegalArgumentException.class,()->custody.request(event,cashier,transfer(item,owner,"HANDOVER",3)));
        assertThrows(AccessDeniedException.class,()->custody.decide(event,cashier,handover,"ACCEPTED",""));
        assertThrows(AccessDeniedException.class,()->custody.decide(event,owner,handover,"ACCEPTED",""));
        assertEquals(1,((Number)weddings.blockers(event).get("handovers")).intValue());
        assertEquals(2,count("SELECT available n FROM item_custody_balance WHERE item_id=? AND holder=?",item,cashier));
        var cancel=transfer(item,owner,"HANDOVER",2);long cancelled=custody.request(event,cashier,cancel);
        custody.decide(event,cashier,cancelled,"CANCELLED","Stayed in box");
        long declined=custody.request(event,cashier,transfer(item,owner,"HANDOVER",2));
        custody.decide(event,owner,declined,"DECLINED","Could not confirm quantity");
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var a=pool.submit(()->custody.decide(event,manager,handover,"ACCEPTED",""));
            var b=pool.submit(()->custody.decide(event,manager,handover,"ACCEPTED",""));
            a.get();b.get();
        }
        assertEquals("PARTIAL",db.one("SELECT custody_status FROM gift_item WHERE id=?",item).get("custody_status"));
        assertEquals(3,count("SELECT held n FROM item_custody_balance WHERE item_id=? AND holder=?",item,manager));
        assertThrows(IllegalArgumentException.class,()->custody.decide(event,manager,handover,"DECLINED","Later change"));
        assertThrows(IllegalArgumentException.class,()->inventory.update(event,owner,
                new ItemInventoryService.Update(item,"Other",1,"","USD","PARTIAL","","","Invalid quantity")));
        assertThrows(IllegalArgumentException.class,()->custody.request(event,manager,transfer(item,cashier,"RETURN",4)));
        long returning=custody.request(event,manager,transfer(item,cashier,"RETURN",3));
        custody.decide(event,cashier,returning,"ACCEPTED","All three received");
        assertEquals("RETURNED",db.one("SELECT custody_status FROM gift_item WHERE id=?",item).get("custody_status"));
        assertEquals(5,count("SELECT held n FROM item_custody_balance WHERE item_id=? AND holder=?",item,cashier));
        assertEquals(0,count("SELECT count(*) n FROM ledger_entry WHERE event_id=?",event));
        assertEquals(0,count("SELECT count(*) n FROM cash_movement WHERE event_id=?",event));
        assertEquals(receipts,count("SELECT count(*) n FROM gift_receipt WHERE gift_id=?",gift));
        assertEquals(2,count("SELECT count(*) n FROM item_transfer_decision d JOIN item_transfer t ON t.id=d.transfer_id WHERE t.item_id=? AND d.outcome='ACCEPTED'",item));
        assertEquals(0,((Number)weddings.blockers(event).get("handovers")).intValue());
        assertThrows(AccessDeniedException.class,()->custody.page(event,outsider,1));

        // Older free-text handovers have no verified named holder. A separate person must accept the opening count.
        long other=finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","0","0",null,"","","Legacy tray","");
        long prior=(long)db.one("SELECT id FROM gift_item WHERE gift_id=?",other).get("id");
        db.update("UPDATE gift_item SET initial_custodian=NULL,custody_status='HANDED_OVER',recipient='Original handwritten name' WHERE id=?",prior);
        assertThrows(IllegalArgumentException.class,()->custody.request(event,owner,transfer(prior,manager,"HANDOVER",1)));
        long baseline=custody.request(event,owner,transfer(prior,manager,"CONFIRM",1));
        assertThrows(AccessDeniedException.class,()->custody.decide(event,owner,baseline,"ACCEPTED",""));
        custody.decide(event,manager,baseline,"ACCEPTED","");
        assertEquals(1,count("SELECT held n FROM item_custody_balance WHERE item_id=? AND holder=?",prior,manager));
        assertTrue(((List<?>)custody.page(event,cashier,1).get("holdings")).stream()
                .map(r->(Map<?,?>)r).noneMatch(r->r.get("item_id").equals(prior)));
        assertEquals("Original handwritten name",db.one("SELECT before_values->>'recipient' AS name FROM item_history WHERE item_id=?",prior).get("name"));
    }
}
