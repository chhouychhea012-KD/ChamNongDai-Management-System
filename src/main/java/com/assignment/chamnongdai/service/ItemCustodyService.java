package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ItemCustodyService {
    private static final String[] HANDLERS={"OWNER","MANAGER","CASHIER"};
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    public ItemCustodyService(Store db,Access access,WeddingService weddings){this.db=db;this.access=access;this.weddings=weddings;}

    public record Request(long item,long recipient,String kind,int quantity,String reason,String location,UUID key) {}

    public long request(long event,long actor,Request form){
        var wedding=weddings.lock(event,actor,HANDLERS);
        db.one("SELECT id FROM app_user WHERE id=? AND enabled FOR SHARE",actor);
        String kind=Rules.choice(form.kind(),"HANDOVER","RETURN","CONFIRM");
        String reason=Rules.text(form.reason(),240),location=Rules.optional(form.location(),160);
        if(form.key()==null || form.quantity()<1 || form.quantity()>10000)throw new IllegalArgumentException("Enter a valid item quantity and request key");
        var prior=db.rows("SELECT * FROM item_transfer WHERE event_id=? AND request_key=?",event,form.key());
        if(!prior.isEmpty()){
            var r=prior.getFirst();
            if(Objects.equals(actor,r.get("requested_by")) && Objects.equals(form.item(),r.get("item_id")) && Objects.equals(form.recipient(),r.get("recipient_id"))
                    && kind.equals(r.get("kind")) && Objects.equals(form.quantity(),r.get("quantity")) && reason.equals(r.get("reason")) && Objects.equals(location,r.get("location")))
                return (long)r.get("id");
            throw new IllegalArgumentException("The original item transfer used different details");
        }
        weddings.state(wedding,"ACTIVE","RECONCILING");
        if(actor==form.recipient())throw new IllegalArgumentException("Choose a different receiving staff member");
        db.one("SELECT id FROM app_user WHERE id=? AND enabled FOR SHARE",form.recipient());
        access.require(event,form.recipient(),HANDLERS);
        var item=db.one("SELECT * FROM gift_item WHERE event_id=? AND id=? FOR UPDATE",event,form.item());
        Object origin=item.get("initial_custodian");
        if("CONFIRM".equals(kind)){
            access.require(event,actor,"OWNER","MANAGER");
            if(origin!=null || !Objects.equals(form.quantity(),item.get("quantity")) || db.exists("""
                    SELECT t.id FROM item_transfer t LEFT JOIN item_transfer_decision d ON d.transfer_id=t.id
                    WHERE t.item_id=? AND d.transfer_id IS NULL
                    """,form.item()))throw new IllegalArgumentException("Confirm the whole unassigned lot exactly once");
        }else{
            if(origin==null)throw new IllegalArgumentException("Confirm the current holder of this historical lot first");
            if("HANDOVER".equals(kind) && origin.equals(form.recipient()))throw new IllegalArgumentException("Choose return to send items back to the original custodian");
            if("RETURN".equals(kind) && !origin.equals(form.recipient()))throw new IllegalArgumentException("Return items to the original named custodian");
            if(!db.exists("SELECT item_id FROM item_custody_balance WHERE event_id=? AND item_id=? AND holder=? AND available>=?",event,form.item(),actor,form.quantity()))
                throw new IllegalArgumentException("The transfer exceeds your available item quantity");
        }
        long id=db.insert("""
                INSERT INTO item_transfer(event_id,item_id,request_key,kind,quantity,unit,requested_by,recipient_id,reason,location)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,event,form.item(),form.key(),kind,form.quantity(),item.get("unit"),actor,form.recipient(),reason,location);
        weddings.auditTarget(event,actor,"ITEM_CUSTODY_REQUESTED",id+" / "+kind+" / "+form.quantity(),"ITEM_CUSTODY_TRANSFER",id);return id;
    }

    public void decide(long event,long actor,long transfer,String outcome,String note){
        var wedding=weddings.lock(event,actor,HANDLERS);
        db.one("SELECT id FROM app_user WHERE id=? AND enabled FOR SHARE",actor);
        outcome=Rules.choice(outcome,"ACCEPTED","DECLINED","CANCELLED");
        String reason="ACCEPTED".equals(outcome)?Rules.optional(note,240):Rules.text(note,240);
        var r=db.one("SELECT * FROM item_transfer WHERE id=? AND event_id=?",transfer,event);
        if("CANCELLED".equals(outcome)){
            if(!Objects.equals(actor,r.get("requested_by")))access.require(event,actor,"OWNER","MANAGER");
        }else if(!Objects.equals(actor,r.get("recipient_id")))throw new AccessDeniedException("Only the named item recipient can acknowledge delivery");
        var decisions=db.rows("SELECT * FROM item_transfer_decision WHERE transfer_id=?",transfer);
        if(!decisions.isEmpty()){
            var d=decisions.getFirst();
            if(outcome.equals(d.get("outcome")) && Objects.equals(actor,d.get("actor_id")) && Objects.equals(reason,d.get("reason")))return;
            throw new IllegalArgumentException("This item transfer already has a decision");
        }
        weddings.state(wedding,"ACTIVE","RECONCILING");
        long item=(long)r.get("item_id");
        var before=db.one("SELECT i.*,to_jsonb(i)::text AS original FROM gift_item i WHERE i.event_id=? AND i.id=? FOR UPDATE",event,item);
        db.update("INSERT INTO item_transfer_decision(transfer_id,actor_id,outcome,reason) VALUES(?,?,?,?)",transfer,actor,outcome,reason);
        if("ACCEPTED".equals(outcome)){
            boolean confirm="CONFIRM".equals(r.get("kind"));
            Long origin=confirm?actor:(Long)before.get("initial_custodian");
            if(confirm && before.get("initial_custodian")!=null)throw new IllegalArgumentException("Item custody was already confirmed");
            if(confirm)db.update("UPDATE gift_item SET initial_custodian=? WHERE id=?",actor,item);
            var balances=db.rows("""
                    SELECT b.held,b.holder,u.display_name FROM item_custody_balance b JOIN app_user u ON u.id=b.holder
                    WHERE b.item_id=? AND b.held>0
                    """,item);
            long held=balances.stream().mapToLong(b->((Number)b.get("held")).longValue()).sum();
            if(held!=((Number)before.get("quantity")).longValue())throw new IllegalArgumentException("Item quantities do not reconcile");
            boolean atOrigin=balances.size()==1 && origin.equals(balances.getFirst().get("holder"));
            String state=balances.size()>1?"PARTIAL":atOrigin?(confirm?"STORED":"RETURNED"):"HANDED_OVER";
            String holder=balances.size()==1?(String)balances.getFirst().get("display_name"):null;
            db.update("""
                    UPDATE gift_item SET custody_status=?,recipient=?,location=?,revision_no=revision_no+1,updated_at=now() WHERE id=?
                    """,state,holder,balances.size()==1?r.get("location"):null,item);
            db.update("""
                    INSERT INTO item_history(item_id,event_id,actor_id,before_status,after_status,reason,before_values,after_values)
                    SELECT id,event_id,?,?,?,?,?::jsonb,to_jsonb(i) FROM gift_item i WHERE id=?
                    """,actor,before.get("custody_status"),state,r.get("reason"),before.get("original"),item);
        }
        weddings.auditTarget(event,actor,"ITEM_CUSTODY_"+outcome,Long.toString(transfer),"ITEM_CUSTODY_TRANSFER",transfer);
    }

    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String,Object> page(long event,long actor,int page){
        access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        if(page<1)throw new IllegalArgumentException("Page must be positive.");
        String role=access.eventRole(event,actor);
        boolean all=!"CASHIER".equals(role), manager=Set.of("OWNER","MANAGER").contains(role);
        var data=new HashMap<String,Object>();
        data.put("event",db.one("SELECT id,name,status FROM wedding WHERE id=?",event));
        data.put("actor",actor);data.put("manager",manager);data.put("directory",all);data.put("handler",!"FINANCE".equals(role));
        data.put("holdings",db.rows("""
                SELECT b.*,i.description,i.unit,i.initial_custodian,u.display_name,gen_random_uuid() AS request_key,origin.display_name AS original_holder FROM item_custody_balance b
                JOIN gift_item i ON i.id=b.item_id JOIN app_user u ON u.id=b.holder JOIN app_user origin ON origin.id=i.initial_custodian
                WHERE b.event_id=? AND b.held>0 AND (? OR b.holder=?) ORDER BY i.id DESC,u.display_name
                """,event,all,actor));
        data.put("recipients",db.rows("""
                SELECT u.id,u.display_name FROM app_user u JOIN wedding w ON w.id=?
                LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=u.id
                WHERE u.enabled AND u.id<>? AND (u.id=w.owner_id OR m.role IN ('MANAGER','CASHIER'))
                ORDER BY u.display_name,u.id
                """,event,actor));
        String history="""
                SELECT t.*,i.description,s.display_name AS sender,r.display_name AS receiver,d.outcome,d.reason AS decision_reason,
                    d.decided_at AT TIME ZONE 'Asia/Phnom_Penh' AS decided_local,t.requested_at AT TIME ZONE 'Asia/Phnom_Penh' AS requested_local,
                    u.display_name AS decision_actor
                FROM item_transfer t JOIN gift_item i ON i.id=t.item_id JOIN app_user s ON s.id=t.requested_by
                JOIN app_user r ON r.id=t.recipient_id LEFT JOIN item_transfer_decision d ON d.transfer_id=t.id
                LEFT JOIN app_user u ON u.id=d.actor_id WHERE t.event_id=? AND (? OR t.requested_by=? OR t.recipient_id=?)
                """;
        data.put("pending",db.rows(history+" AND d.transfer_id IS NULL ORDER BY t.id",event,all,actor,actor));
        var rows=db.rows(history+" AND d.transfer_id IS NOT NULL ORDER BY d.decided_at DESC,t.id DESC LIMIT 31 OFFSET ?",
                event,all,actor,actor,(page-1L)*30);
        data.put("history",rows.stream().limit(30).toList());data.put("next",rows.size()>30);data.put("page",page);
        data.put("legacy",manager?db.rows("""
                SELECT i.id AS item_id,i.description,i.quantity AS available,i.unit,i.recipient,gen_random_uuid() AS request_key FROM gift_item i WHERE i.event_id=?
                AND i.initial_custodian IS NULL AND NOT EXISTS(SELECT 1 FROM item_transfer t WHERE t.item_id=i.id AND
                    NOT EXISTS(SELECT 1 FROM item_transfer_decision d WHERE d.transfer_id=t.id)) ORDER BY i.id
                """,event):List.of());
        return data;
    }
}
