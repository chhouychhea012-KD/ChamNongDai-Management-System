package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventOwnership {
    private final Store db;
    private final WeddingService weddings;
    private final PasswordEncoder passwords;

    public EventOwnership(Store db, WeddingService weddings, PasswordEncoder passwords) {
        this.db=db;
        this.weddings=weddings;
        this.passwords=passwords;
    }

    public List<Map<String,Object>> pending(long event, long actor) {
        return db.rows("""
            SELECT t.id,t.requested_by,t.recipient,t.reason,t.expires_at,u.display_name
            FROM event_owner_transfer t JOIN app_user u ON u.id=t.recipient JOIN wedding w ON w.id=t.event_id
            WHERE t.event_id=? AND (t.requested_by=? OR t.recipient=?) AND t.status='PENDING'
              AND t.expires_at>now() AND w.owner_id=t.requested_by
            """,event,actor,actor);
    }

    public void propose(long event, long actor, long recipient, String password, String reason) {
        var current=weddings.lock(event,actor,"OWNER");
        weddings.state(current,"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        confirm(actor,password);
        String role=memberRole(event,recipient);
        db.update("UPDATE event_owner_transfer SET status='REVOKED',decided_at=now() WHERE event_id=? AND status='PENDING'",event);
        long transfer=db.insert("""
            INSERT INTO event_owner_transfer(event_id,requested_by,recipient,recipient_role,reason)
            VALUES(?,?,?,?,?)
            """,event,actor,recipient,role,Rules.text(reason,240));
        AuditTrail.record(db,event,actor,"EVENT_OWNER_PROPOSED","Ownership transfer proposed","EVENT_OWNER_TRANSFER",transfer,"SUCCESS",Map.of("owner_id",actor),Map.of("recipient_id",recipient,"status","PENDING"),reason);
    }

    public void decide(long event, long actor, long transfer, String action, String password) {
        var current=weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER","RECEPTION","VIEWER","FAMILY_MEMBER");
        var request=db.one("""
            SELECT * FROM event_owner_transfer WHERE id=? AND event_id=? AND status='PENDING' AND expires_at>now() FOR UPDATE
            """,transfer,event);
        String status=Rules.choice(action,"ACCEPTED","REVOKED","DECLINED");
        long owner=(Long)request.get("requested_by");
        long recipient=(Long)request.get("recipient");
        boolean authorized=status.equals("REVOKED") ? actor==owner : actor==recipient;
        if (!authorized || !current.get("owner_id").equals(owner))
            throw new AccessDeniedException("Event access denied");
        if (status.equals("ACCEPTED")) {
            weddings.state(current,"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
            confirm(actor,password);
            db.one("SELECT id FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE' FOR SHARE",owner);
            if (!memberRole(event,recipient).equals(request.get("recipient_role")))
                throw new IllegalArgumentException("The member role has changed. Refresh the team page.");
            db.update("DELETE FROM event_member WHERE event_id=? AND user_id=?",event,recipient);
            db.update("UPDATE wedding SET owner_id=? WHERE id=?",recipient,event);
            db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'MANAGER')",event,owner);
        }
        db.update("UPDATE event_owner_transfer SET status=?,decided_at=now() WHERE id=?",status,transfer);
        AuditTrail.record(db,event,actor,"EVENT_OWNER_"+status,"Ownership transfer decision","EVENT_OWNER_TRANSFER",transfer,
                status.equals("DECLINED")?"REJECTED":status.equals("REVOKED")?"CANCELLED":"SUCCESS",
                Map.of("owner_id",owner,"status","PENDING"),Map.of("owner_id",status.equals("ACCEPTED")?recipient:owner,"status",status),null);
    }

    private String memberRole(long event,long user) {
        return (String)db.one("""
            SELECT m.role FROM event_member m JOIN app_user u ON u.id=m.user_id
            WHERE m.event_id=? AND m.user_id=? AND u.enabled AND u.lifecycle='ACTIVE' AND u.verified_at IS NOT NULL FOR SHARE OF u,m
            """,event,user).get("role");
    }

    private void confirm(long actor,String password) {
        var account=db.one("SELECT password_hash FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE' FOR SHARE",actor);
        if (password==null || !passwords.matches(password,(String)account.get("password_hash")))
            throw new IllegalArgumentException("Confirm your current password");
    }
}
