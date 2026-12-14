package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReceiptShareService {
    private static final SecureRandom RANDOM=new SecureRandom();
    private final Store db;
    private final WeddingService weddings;
    public ReceiptShareService(Store db,WeddingService weddings){this.db=db;this.weddings=weddings;}
    public String issue(long event,long actor,long gift) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var receipt=db.one("SELECT id FROM gift_receipt WHERE event_id=? AND gift_id=? ORDER BY version DESC LIMIT 1",event,gift);
        byte[] bytes=new byte[32];
        RANDOM.nextBytes(bytes);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            INSERT INTO receipt_share(event_id,gift_id,receipt_id,digest,expires_at,issued_by) VALUES(?,?,?,?,now()+interval '7 days',?)
            ON CONFLICT(event_id,gift_id) DO UPDATE SET receipt_id=excluded.receipt_id,digest=excluded.digest,
                expires_at=excluded.expires_at,issued_by=excluded.issued_by,revoked_at=NULL
            """,event,gift,receipt.get("id"),IdentityService.digest(code),actor);
        weddings.auditTarget(event,actor,"RECEIPT_ACCESS_ISSUED",Long.toString(gift),"GIFT",gift);
        return code;
    }
    public void revoke(long event,long actor,long gift) {
        weddings.lock(event,actor,"OWNER","MANAGER","FINANCE");
        if(db.update("UPDATE receipt_share SET revoked_at=now() WHERE event_id=? AND gift_id=? AND revoked_at IS NULL",event,gift)==1)
            weddings.auditTarget(event,actor,"RECEIPT_ACCESS_REVOKED",Long.toString(gift),"GIFT",gift);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> redeem(String code) {
        if(code==null || !code.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("Receipt code unavailable");
        var result=db.rows("""
            SELECT r.event_name,r.hosts_at_receipt,coalesce(r.receipt_code,r.event_id||'-'||r.gift_id) receipt_code,r.version,r.recorded_at,r.giver,r.usd,r.khr,r.pending_usd,r.pending_khr,r.items,
                EXISTS(SELECT 1 FROM gift_receipt newer WHERE newer.gift_id=r.gift_id AND newer.version>r.version) AS superseded
            FROM receipt_share s JOIN gift_receipt r ON r.id=s.receipt_id AND r.event_id=s.event_id AND r.gift_id=s.gift_id
            WHERE s.digest=? AND s.expires_at>now() AND s.revoked_at IS NULL
            """,IdentityService.digest(code));
        if(result.isEmpty()) throw new IllegalArgumentException("Receipt code unavailable");
        return result.getFirst();
    }
}
