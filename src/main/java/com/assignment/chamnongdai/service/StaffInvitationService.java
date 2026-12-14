package com.assignment.chamnongdai.service;
import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import java.security.SecureRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StaffInvitationService {
    private static final SecureRandom RANDOM=new SecureRandom();
    private final Store db;
    private final WeddingService weddings;
    public StaffInvitationService(Store db,WeddingService weddings){this.db=db;this.weddings=weddings;}
    public String invite(long event,long actor,String email,String role) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE");
        email=PlatformService.email(email);
        Rules.choice(role,"MANAGER","FINANCE","RECEPTION","CASHIER","VIEWER","FAMILY_MEMBER");
        if(db.exists("""
            SELECT u.id FROM app_user u JOIN wedding w ON w.id=? LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=u.id
            WHERE u.email=? AND (u.id=w.owner_id OR m.user_id IS NOT NULL)
            """,event,email)) throw new IllegalArgumentException("This person is already on the event team");
        byte[] bytes=new byte[32]; RANDOM.nextBytes(bytes);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("UPDATE staff_invitation SET status='REVOKED' WHERE event_id=? AND email=? AND status='PENDING'",event,email);
        long id=db.insert("INSERT INTO staff_invitation(event_id,email,role,digest,expires_at,issued_by) VALUES(?,?,?,?,now()+interval '7 days',?)",
            event,email,role,IdentityService.digest(code),actor);
        weddings.auditTarget(event,actor,"STAFF_INVITED",Long.toString(id),"STAFF_INVITATION",id);
        return code;
    }
    public void revoke(long event,long actor,long id) {
        weddings.lock(event,actor,"OWNER");
        if(db.update("UPDATE staff_invitation SET status='REVOKED' WHERE event_id=? AND id=? AND status='PENDING'",event,id)!=1)
            throw new IllegalArgumentException("Invitation unavailable");
        weddings.auditTarget(event,actor,"STAFF_INVITATION_REVOKED",Long.toString(id),"STAFF_INVITATION",id);
    }
    public Long respond(long actor,String code,boolean accept) {
        if(code==null || !code.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("Invitation unavailable");
        String hash=IdentityService.digest(code);
        var row=db.one("""
            SELECT i.*,w.owner_id FROM staff_invitation i JOIN wedding w ON w.id=i.event_id
            JOIN app_user u ON u.email=i.email AND u.enabled AND u.verified_at IS NOT NULL
            WHERE i.digest=? AND i.status='PENDING' AND i.expires_at>now() AND u.id=? FOR UPDATE OF w,i
            """,hash,actor);
        long event=((Number)row.get("event_id")).longValue();
        if(accept) {
            long owner=((Number)row.get("owner_id")).longValue();
            if(owner!=((Number)row.get("issued_by")).longValue()) throw new IllegalArgumentException("Request a new invitation from the current event owner");
            if(db.exists("SELECT user_id FROM event_member WHERE event_id=? AND user_id=?",event,actor))
                throw new IllegalArgumentException("Already assigned to this event");
            weddings.member(event,owner,(String)row.get("email"),(String)row.get("role"));
        }
        db.update("UPDATE staff_invitation SET status=? WHERE id=?",accept?"ACCEPTED":"DECLINED",row.get("id"));
        AuditTrail.record(db,event,actor,accept?"STAFF_INVITATION_ACCEPTED":"STAFF_INVITATION_DECLINED","Staff invitation response","STAFF_INVITATION",row.get("id"),accept?"SUCCESS":"REJECTED",java.util.Map.of("status","PENDING"),java.util.Map.of("status",accept?"ACCEPTED":"DECLINED"),null);
        return accept?event:null;
    }
}
