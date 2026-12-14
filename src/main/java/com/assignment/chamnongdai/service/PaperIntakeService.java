package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PaperIntakeService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final FinanceService finance;
    public PaperIntakeService(Store db,Access access,WeddingService weddings,FinanceService finance) {
        this.db=db;this.access=access;this.weddings=weddings;this.finance=finance;
    }
    public Map<String,Object> list(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        String role=access.eventRole(event,actor);
        return Map.of("event",db.one("SELECT id,name,status,fx FROM wedding WHERE id=?",event),"role",role,"actor",actor,
            "guests",db.rows("SELECT id,name FROM guest WHERE event_id=? AND NOT archived ORDER BY name,id LIMIT 200",event),
            "entries",db.rows("""
                SELECT r.*,g.name FROM paper_intake r JOIN guest g ON g.id=r.guest_id WHERE r.event_id=?
                AND (? OR r.transcriber=?) ORDER BY r.id DESC
                """,event,!"CASHIER".equals(role),actor));
    }
    public record Entry(String code,long guest,String usd,String khr,String item,String fx) {}
    public long submit(long event,long actor,Entry input) {return submit(event,actor,input,null);}
    long submit(long event,long actor,Entry input,Long replaces) {
        var wedding=weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        weddings.state(wedding,"ACTIVE");
        String code=Rules.text(input.code,80).toUpperCase(Locale.ROOT);
        var gift=GiftInput.parse(input.guest,input.usd,input.khr,"0","0",null,null,null,input.item,null);
        var fx=Rules.rate(input.fx);
        db.one("SELECT id FROM guest WHERE id=? AND event_id=? AND NOT archived",input.guest,event);
        var found=replaces==null
                ?db.rows("SELECT * FROM paper_intake WHERE event_id=? AND paper_code=? ORDER BY id LIMIT 1",event,code)
                :db.rows("SELECT * FROM paper_intake WHERE event_id=? AND replaces_id=?",event,replaces);
        if(!found.isEmpty()) {
            var old=found.getFirst();
            if(((Number)old.get("transcriber")).longValue()!=actor || ((Number)old.get("guest_id")).longValue()!=input.guest
               || gift.cashUsd().compareTo((BigDecimal)old.get("usd"))!=0 || gift.cashKhr().compareTo((BigDecimal)old.get("khr"))!=0
               || fx.compareTo((BigDecimal)old.get("recorded_fx"))!=0 || !Objects.equals(gift.item(),old.get("item")))
                throw new IllegalArgumentException("Paper reference already submitted with different details");
            return ((Number)old.get("id")).longValue();
        }
        if(fx.compareTo((BigDecimal)wedding.get("fx"))!=0) throw new IllegalArgumentException("The paper exchange rate differs from the event rate");
        long id=db.insert("""
            INSERT INTO paper_intake(event_id,paper_code,guest_id,usd,khr,item,recorded_fx,transcriber,replaces_id)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,event,code,input.guest,gift.cashUsd(),gift.cashKhr(),gift.item(),fx,actor,replaces);
        EventDecisionPolicy.capture(db,event,"PAPER",id,1,actor,null);
        weddings.auditTarget(event,actor,"PAPER_SUBMITTED",Long.toString(id),"PAPER",id);
        return id;
    }
    public void review(long event,long actor,long id,String decision,Long existingGift,String note) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE");
        decision=Rules.choice(decision,"APPROVED","REJECTED","DUPLICATE");
        note=Rules.text(note,400);
        var r=db.one("SELECT * FROM paper_intake WHERE event_id=? AND id=?",event,id);
        if(((Number)r.get("transcriber")).longValue()==actor) throw new IllegalArgumentException("Choose an independent reviewer");
        if("DUPLICATE".equals(decision)) {
            db.one("SELECT id FROM gift WHERE event_id=? AND guest_id=? AND id=?",event,r.get("guest_id"),existingGift);
        } else existingGift=null;
        if("PENDING".equals(r.get("state")) && !EventDecisionPolicy.vote(db,event,"PAPER",id,actor,decision.equals("APPROVED"),note,Objects.toString(existingGift,null)))return;
        if(db.update("""
            UPDATE paper_intake SET state=?,reviewer=?,decision_note=?,gift_id=? WHERE id=? AND
            (state='PENDING' OR (state='APPROVED' AND ?='REJECTED'))
            """,decision,actor,note,existingGift,id,decision)!=1) throw new IllegalArgumentException("Paper entry has already been reviewed");
        AuditTrail.record(db,event,actor,"PAPER_"+decision,Long.toString(id),"PAPER",id,"APPROVED".equals(decision)?"SUCCESS":"REJECTED",Map.of("status",r.get("state")),Map.of("status",decision),note);
    }
    public long post(long event,long actor,long id) {
        var w=weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        var r=db.one("SELECT * FROM paper_intake WHERE event_id=? AND id=? AND transcriber=?",event,id,actor);
        if("POSTED".equals(r.get("state"))) return ((Number)r.get("gift_id")).longValue();
        weddings.state(w,"ACTIVE");
        if(!"APPROVED".equals(r.get("state")) || ((BigDecimal)r.get("recorded_fx")).compareTo((BigDecimal)w.get("fx"))!=0)
            throw new IllegalArgumentException("Independent approval and the original exchange rate are required");
        long gift=finance.record(event,actor,((Number)r.get("guest_id")).longValue(),r.get("request_key").toString(),
            r.get("usd").toString(),r.get("khr").toString(),"0","0",null,null,null,(String)r.get("item"),null);
        db.update("UPDATE paper_intake SET state='POSTED',gift_id=? WHERE id=?",gift,id);
        weddings.auditTarget(event,actor,"PAPER_POSTED",id+" / "+gift,"PAPER",id);
        return gift;
    }
}
