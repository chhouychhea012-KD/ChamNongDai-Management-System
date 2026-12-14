package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CustodyService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;

    public CustodyService(Store db,WeddingService weddings,Access access){
        this.db=db;this.weddings=weddings;this.access=access;
    }

    public void create(long event,long owner,String name,long custodian){
        weddings.state(weddings.lock(event,owner,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        access.require(event,custodian,"OWNER","MANAGER","FINANCE","CASHIER");
        long id=db.insert("INSERT INTO custody_account(event_id,name,custodian_id) VALUES(?,?,?)",event,Rules.text(name,120),custodian);
        weddings.auditTarget(event,owner,"CUSTODY_ACCOUNT_CREATED",Long.toString(id),"CUSTODY_ACCOUNT",id);
    }

    private record Holder(Long shift,Long account,long user,String label) {}

    private Holder account(long event,long id){
        var a=db.one("SELECT name,custodian_id FROM custody_account WHERE event_id=? AND id=?",event,id);
        return new Holder(null,id,(long)a.get("custodian_id"),(String)a.get("name"));
    }

    private Holder shift(long event,Long id,long actor){
        var s=id==null
                ?db.one("SELECT id,user_id FROM cashier_shift WHERE event_id=? AND user_id=? AND status='OPEN'",event,actor)
                :db.one("SELECT id,user_id FROM cashier_shift WHERE event_id=? AND id=? AND status='OPEN'",event,id);
        return new Holder((Long)s.get("id"),null,(long)s.get("user_id"),"Shift "+s.get("id"));
    }

    private BigDecimal balance(long event,Holder source,String currency){
        var row=source.shift()!=null
                ?db.one("SELECT expected_usd AS usd,expected_khr AS khr FROM cashier_shift_balance WHERE event_id=? AND id=?",event,source.shift())
                :db.one("SELECT usd,khr FROM custody_balance WHERE event_id=? AND id=?",event,source.account());
        return (BigDecimal)row.get("USD".equals(currency)?"usd":"khr");
    }

    public void request(long event,long actor,Long sourceAccount,Long destinationAccount,Long destinationShift,
                        String recipient,String currency,String value,String reason,UUID key){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var amount=Rules.money(value,currency,true);
        reason=Rules.optional(reason,500);
        if(destinationAccount!=null && destinationShift!=null)throw new IllegalArgumentException("Choose one receiving account or shift.");
        boolean external=destinationAccount==null && destinationShift==null;
        recipient=external?Rules.text(recipient,120):null;
        if(!external)reason=Rules.text(reason,500);
        var prior=db.rows("SELECT * FROM handover WHERE event_id=? AND request_key=?",event,key);
        if(!prior.isEmpty()){
            var h=prior.getFirst();
            if(Objects.equals(actor,h.get("requested_by")) && Objects.equals(sourceAccount,h.get("source_account"))
                    && Objects.equals(destinationAccount,h.get("destination_account")) && Objects.equals(destinationShift,h.get("destination_shift"))
                    && currency.equals(h.get("currency")) && amount.compareTo((BigDecimal)h.get("amount"))==0
                    && Objects.equals(reason,h.get("reason")) && (!external || recipient.equals(h.get("recipient"))))return;
            throw new IllegalArgumentException("This transfer request key has already been used with other details.");
        }
        Holder source=sourceAccount==null?shift(event,null,actor):account(event,sourceAccount);
        if(source.user()!=actor)throw new AccessDeniedException("Only the current custodian can release cash.");
        Holder destination=external?null:(destinationAccount!=null?account(event,destinationAccount):shift(event,destinationShift,actor));
        if(destination!=null) access.require(event,destination.user(),"OWNER","MANAGER","FINANCE","CASHIER");
        if(destination!=null && destination.user()==actor)throw new IllegalArgumentException("Choose a different receiving custodian.");
        BigDecimal held=(BigDecimal)db.one("""
                SELECT coalesce(sum(amount),0) AS reserved FROM handover WHERE event_id=? AND currency=? AND status='PENDING'
                AND (source_account=? OR shift_id=?)
                """,event,currency,sourceAccount,source.shift()).get("reserved");
        if(source.shift()!=null){
            var refunds=db.one("""
                    SELECT coalesce(sum(-a.delta),0) AS reserved FROM adjustment a JOIN payment p ON p.id=a.payment_id
                    WHERE a.event_id=? AND p.currency=? AND a.status IN ('PENDING','AUTHORIZED') AND a.delta<0
                    AND CASE WHEN a.kind='REFUND' THEN a.refund_shift_id ELSE p.shift_id END=?
                    """,event,currency,source.shift());
            held=held.add((BigDecimal)refunds.get("reserved"));
        }
        if(balance(event,source,currency).subtract(held).compareTo(amount)<0)throw new IllegalArgumentException("Insufficient unreserved cash.");
        long id=db.insert("""
                INSERT INTO handover(event_id,shift_id,source_account,destination_account,destination_shift,
                    currency,amount,recipient,requested_by,reason,request_key) VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """,event,source.shift(),sourceAccount,destinationAccount,destinationShift,currency,amount,
                external?recipient:destination.label(),actor,reason,key);
        EventDecisionPolicy.capture(db,event,"HANDOVER",id,1,actor,null);
        weddings.auditTarget(event,actor,"HANDOVER_REQUESTED",Long.toString(id),"HANDOVER",id);
    }

    public void cancel(long event,long actor,long id,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var h=db.one("SELECT * FROM handover WHERE event_id=? AND id=?",event,id);
        if(!Objects.equals(h.get("requested_by"),actor))throw new AccessDeniedException("Only the transfer requester may withdraw.");
        reason=Rules.text(reason,500);
        if("CANCELLED".equals(h.get("status")) && reason.equals(h.get("withdrawal_reason")))return;
        if(!"PENDING".equals(h.get("status")) || h.get("acknowledged_by")!=null)
            throw new IllegalArgumentException("Only an unacknowledged pending transfer can be withdrawn.");
        db.update("UPDATE handover SET status='CANCELLED',withdrawal_reason=?,withdrawn_at=now(),withdrawn_by=? WHERE id=?",reason,actor,id);
        weddings.auditTarget(event,actor,"HANDOVER_WITHDRAWN",Long.toString(id),"HANDOVER",id);
    }
    public void acknowledge(long event,long actor,long id){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var h=db.one("SELECT * FROM handover WHERE event_id=? AND id=?",event,id);
        if(h.get("destination_account")==null && h.get("destination_shift")==null)
            throw new IllegalArgumentException("External handovers need an independently witnessed receipt.");
        Holder receiver=h.get("destination_account")!=null?account(event,(long)h.get("destination_account")):shift(event,(Long)h.get("destination_shift"),actor);
        if(receiver.user()!=actor)throw new AccessDeniedException("Only the named recipient can acknowledge receiving cash.");
        if(Objects.equals(h.get("acknowledged_by"),actor))return;
        if(!"PENDING".equals(h.get("status")))throw new IllegalArgumentException("Transfer already resolved.");
        db.update("UPDATE handover SET acknowledged_by=?,acknowledged_at=now() WHERE event_id=? AND id=?",actor,event,id);
        weddings.auditTarget(event,actor,"HANDOVER_ACKNOWLEDGED",Long.toString(id),"HANDOVER",id);
    }

    public void review(long event,long actor,long id,boolean approve){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var h=db.one("SELECT * FROM handover WHERE event_id=? AND id=?",event,id);
        String decision=approve?"CONFIRMED":"REJECTED";
        if(Objects.equals(h.get("requested_by"),actor))throw new IllegalArgumentException("An independent reviewer is required.");
        if(decision.equals(h.get("status")) && Objects.equals(actor,h.get("confirmed_by")))return;
        if(!"PENDING".equals(h.get("status")))throw new IllegalArgumentException("Transfer already resolved.");
        if(approve){
            boolean internal=h.get("destination_shift")!=null || h.get("destination_account")!=null;
            if(internal && h.get("acknowledged_by")==null)throw new IllegalArgumentException("The receiving custodian must acknowledge the cash first.");
            Holder source=h.get("source_account")!=null?account(event,(long)h.get("source_account")):shift(event,(Long)h.get("shift_id"),actor);
            BigDecimal amount=(BigDecimal)h.get("amount");
            String currency=(String)h.get("currency");
            if(balance(event,source,currency).compareTo(amount)<0)throw new IllegalArgumentException("Cash unavailable.");
            if(!EventDecisionPolicy.vote(db,event,"HANDOVER",id,actor,true,null,Objects.toString(h.get("acknowledged_by"),"EXTERNAL")))return;
            post(event,id,source,currency,amount.negate());
            if(internal){
                Holder target=h.get("destination_account")!=null?account(event,(long)h.get("destination_account")):shift(event,(Long)h.get("destination_shift"),actor);
                post(event,id,target,currency,amount);
            }
        }else if(!EventDecisionPolicy.vote(db,event,"HANDOVER",id,actor,false,null,null))return;
        db.update("UPDATE handover SET status=?,confirmed_by=?,reviewed_at=now() WHERE event_id=? AND id=?",decision,actor,event,id);
        AuditTrail.record(db,event,actor,"HANDOVER_REVIEWED",id+" / "+decision,"HANDOVER",id,approve?"SUCCESS":"REJECTED",Map.of("status",h.get("status")),Map.of("status",decision),null);
    }

    private void post(long event,long id,Holder holder,String currency,BigDecimal amount){
        if(holder.shift()!=null){
            db.insert("INSERT INTO cash_movement(event_id,shift_id,currency,amount,kind,reference_id) VALUES(?,?,?,?,?,?)",
                    event,holder.shift(),currency,amount,amount.signum()<0?"HANDOVER_OUT":"HANDOVER_IN",id);
        }else{
            db.insert("INSERT INTO custody_movement(event_id,account_id,handover_id,currency,amount) VALUES(?,?,?,?,?)",
                    event,holder.account(),id,currency,amount);
        }
    }
}
