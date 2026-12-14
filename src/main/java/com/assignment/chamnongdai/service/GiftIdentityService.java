package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GiftIdentityService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    private final ReceiptShareService shares;

    public GiftIdentityService(Store db,WeddingService weddings,Access access,ReceiptShareService shares){
        this.db=db;this.weddings=weddings;this.access=access;this.shares=shares;
    }
    public record Request(long gift,long version,UUID key,String giver,String side,String groupName,String reason,Long targetGuest){
        public Request(long gift,long version,UUID key,String giver,String side,String groupName,String reason){
            this(gift,version,key,giver,side,groupName,reason,null);
        }
    }
    public long request(long event,long actor,Request input){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var gift=db.one("SELECT * FROM effective_gift WHERE event_id=? AND id=?",event,input.gift());
        if("CASHIER".equals(access.eventRole(event,actor)) && !Objects.equals(actor,gift.get("created_by")))
            throw new AccessDeniedException("Own gift only");
        String giver=Rules.text(input.giver(),160),side=Rules.choice(input.side(),"BRIDE","GROOM","SHARED");
        String group=Rules.optional(input.groupName(),120),reason=Rules.text(input.reason(),500);
        if(input.key()==null)throw new IllegalArgumentException("Request key required.");
        var prior=db.rows("SELECT * FROM gift_identity_request WHERE event_id=? AND request_key=?",event,input.key());
        if(!prior.isEmpty()){
            var r=prior.getFirst();
            if(Objects.equals(actor,r.get("requested_by")) && Objects.equals(input.gift(),r.get("gift_id")) &&
                    Objects.equals(input.version(),r.get("previous_revision")) && giver.equals(r.get("giver")) &&
                    side.equals(r.get("side")) && Objects.equals(group,r.get("group_name")) && reason.equals(r.get("reason")) &&
                    Objects.equals(input.targetGuest(),r.get("target_guest")))
                return (long)r.get("id");
            throw new IllegalArgumentException("Request key already used.");
        }
        if(!Objects.equals(input.version(),gift.get("identity_revision")))throw new IllegalArgumentException("Review a fresh preview.");
        if(group!=null && !Objects.equals(group,gift.get("group_label")) &&
                !db.exists("SELECT id FROM guest_group WHERE event_id=? AND name=?",event,group))
            throw new IllegalArgumentException("Group is unavailable.");
        if(input.targetGuest()!=null) db.one("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,input.targetGuest());
        if(giver.equals(gift.get("giver_name")) && side.equals(gift.get("side")) && Objects.equals(group,gift.get("group_label")) &&
                (input.targetGuest()==null || input.targetGuest().equals(gift.get("guest_id"))))
            throw new IllegalArgumentException("The proposed identity matches the current gift.");
        long id=db.insert("""
                INSERT INTO gift_identity_request(event_id,gift_id,previous_revision,requested_by,giver,side,group_name,reason,request_key,target_guest)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,event,input.gift(),input.version(),actor,giver,side,group,reason,input.key(),input.targetGuest());
        EventDecisionPolicy.capture(db,event,"IDENTITY",id,1,actor,null);
        weddings.auditTarget(event,actor,"GIFT_IDENTITY_REQUESTED",Long.toString(id),"GIFT_IDENTITY_REQUEST",id);return id;
    }

    public void decide(long event,long actor,long id,boolean approve,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var r=db.one("SELECT * FROM gift_identity_request WHERE event_id=? AND id=?",event,id);
        if(Objects.equals(actor,r.get("requested_by")))throw new IllegalArgumentException("A separate reviewer is required.");
        String outcome=approve?"APPROVED":"REJECTED";reason=Rules.text(reason,500);
        if(outcome.equals(r.get("status")) && Objects.equals(actor,r.get("reviewed_by")) && reason.equals(r.get("decision_reason")))return;
        if(!"PENDING".equals(r.get("status")))throw new IllegalArgumentException("Already reviewed.");
        if(approve && r.get("target_guest")!=null) db.one("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,r.get("target_guest"));
        var gift=db.one("SELECT identity_revision,guest_id FROM effective_gift WHERE event_id=? AND id=?",event,r.get("gift_id"));
        if(approve && !Objects.equals(gift.get("identity_revision"),r.get("previous_revision")))throw new IllegalArgumentException("Review a fresh preview.");
        if(!EventDecisionPolicy.vote(db,event,"IDENTITY",id,actor,approve,reason,Objects.toString(r.get("previous_revision"),null)))return;
        db.update("UPDATE gift_identity_request SET status=?,reviewed_by=?,reviewed_at=now(),decision_reason=? WHERE id=?",outcome,actor,reason,id);
        if(approve){
            long giftId=(long)r.get("gift_id");
            reviseReceipt(event,giftId,false);
            if(r.get("target_guest")!=null && !Objects.equals(r.get("target_guest"),gift.get("guest_id"))) shares.revoke(event,actor,giftId);
        }
        AuditTrail.record(db,event,actor,"GIFT_IDENTITY_REVIEWED",id+" / "+outcome,"GIFT_IDENTITY_REQUEST",id,approve?"SUCCESS":"REJECTED",java.util.Map.of("status",r.get("status")),java.util.Map.of("status",outcome),reason);
    }

    /** The caller holds the event lock. Preserve all amounts and original event/recorder details. */
    void reviseReceipt(long event,long gift,boolean reviseItems){
        db.update("""
                INSERT INTO gift_receipt(event_id,gift_id,version,giver,side,event_name,recorded_at,cashier,items,usd,khr,pending_usd,pending_khr)
                SELECT r.event_id,r.gift_id,r.version+1,g.giver_name,g.side,r.event_name,r.recorded_at,r.cashier,
                    CASE WHEN ? THEN coalesce((SELECT string_agg(CASE WHEN i.unit='PIECE' AND i.category='Other' THEN CASE WHEN i.quantity=1 THEN i.description ELSE i.quantity::text||' × '||i.description END ELSE concat(i.description,' (',i.quantity,' ',i.unit,' · ',i.category,')') END,', ' ORDER BY i.id)
                              FROM gift_item i WHERE i.gift_id=g.id),'') ELSE r.items END,r.usd,r.khr,r.pending_usd,r.pending_khr
                FROM gift_receipt r JOIN effective_gift g ON g.id=r.gift_id WHERE r.event_id=? AND r.gift_id=? ORDER BY r.version DESC LIMIT 1
                """,reviseItems,event,gift);
    }
}
