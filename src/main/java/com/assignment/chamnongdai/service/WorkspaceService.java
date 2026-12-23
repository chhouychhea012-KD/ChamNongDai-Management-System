package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WorkspaceService {
    private static final java.security.SecureRandom INVITATION_RANDOM=new java.security.SecureRandom();
    private final Store db;
    private final WeddingService weddings;
    private final CeremonyService ceremonies;
    private final PrivateImageService images;
    private final org.springframework.security.crypto.password.PasswordEncoder passwords;

    public WorkspaceService(Store db, WeddingService weddings,CeremonyService ceremonies, PrivateImageService images, org.springframework.security.crypto.password.PasswordEncoder passwords) {
        this.db = db;
        this.weddings = weddings; this.ceremonies=ceremonies;
        this.passwords=passwords;
        this.images=images;
    }

    public record Profile(String name, String kind, String locale, String currency, String contact, String address) {}
    public record EventForm(Long workspace, String ceremony, String name, String bride, String groom,
                            String host, String venue, LocalDate date, String fx) {}

    public record EventDetails(java.time.LocalDateTime start,java.time.LocalDateTime end,String address,String contact,
                               Integer expected,String baseCurrency,String eventLocale,Boolean groupDefaults) {}
    @Transactional(rollbackFor=java.io.IOException.class)
    public long createEvent(long actor,EventForm form,EventDetails detail,org.springframework.web.multipart.MultipartFile cover)
            throws java.io.IOException {
        long event=createEvent(actor,form,detail);
        if (cover!=null && !cover.isEmpty()) {
            UUID image=images.upload(event,actor,"PROFILE",event,"Event cover image",cover);
            db.update("UPDATE wedding SET cover_image=? WHERE id=?",image,event);
        }
        return event;
    }

    public long createEvent(long actor,EventForm form,EventDetails detail) {
        long id=createEvent(actor,form);
        var workspace=db.one("SELECT s.locale,s.currency,w.accept_usd,w.accept_khr,w.base_currency FROM wedding w JOIN workspace s ON s.id=w.workspace_id WHERE w.id=?",id);
        String currency=detail.baseCurrency==null||detail.baseCurrency.isBlank()?(String)workspace.get("currency"):detail.baseCurrency;
        String locale=detail.eventLocale==null||detail.eventLocale.isBlank()?(String)workspace.get("locale"):detail.eventLocale;
        boolean usd=(boolean)workspace.get("accept_usd"),khr=(boolean)workspace.get("accept_khr");
        if((detail.baseCurrency==null||detail.baseCurrency.isBlank()) && (currency.equals("USD")&&!usd||currency.equals("KHR")&&!khr))
            currency=(String)workspace.get("base_currency");
        ceremonies.settings(id,actor,new CeremonyService.Settings(usd,khr,currency,locale,false,detail.start,detail.end,detail.address,detail.expected));
        if(detail.eventLocale==null || detail.eventLocale.isBlank())
            ScopedSettings.remember(db,"EVENT",id,actor,"locale",null);
        db.update("UPDATE wedding SET event_contact=? WHERE id=?",Rules.optional(detail.contact,160),id);
        if(Boolean.TRUE.equals(detail.groupDefaults)) db.update("""
            INSERT INTO guest_group(event_id,name,name_km,side,display_order)
            SELECT ?,d.name_en,d.name_km,d.side,d.position FROM ceremony_group_default d JOIN wedding w ON w.ceremony_code=d.ceremony_code
            WHERE w.id=? AND d.active
            """,id,id);
        return id;
    }

    public List<Map<String,Object>> directory(long actor) {
        return db.rows("""
            SELECT w.*, CASE WHEN owner_id=? THEN 'OWNER' ELSE m.role END AS access_role,
                   (w.owner_id=? OR coalesce(m.family_history,false)) AS history_allowed
            FROM workspace w LEFT JOIN workspace_member m ON m.workspace_id=w.id AND m.user_id=?
            WHERE w.owner_id=? OR m.user_id IS NOT NULL ORDER BY w.archived,w.name,w.id
            """, actor, actor, actor, actor);
    }

    public Map<String,Object> scope(long workspace, long actor, boolean write) {
        var rows = db.rows("""
            SELECT w.*, CASE WHEN w.owner_id=? THEN 'OWNER' ELSE m.role END AS access_role,
                   (w.owner_id=? OR coalesce(m.family_history,false)) AS history_allowed
            FROM workspace w LEFT JOIN workspace_member m ON m.workspace_id=w.id AND m.user_id=?
            WHERE w.id=? AND (w.owner_id=? OR m.user_id IS NOT NULL) AND EXISTS(SELECT 1 FROM app_user WHERE id=? AND enabled)
            """ + (write ? " FOR UPDATE OF w" : ""), actor,actor,actor,workspace,actor,actor);
        if (rows.isEmpty()) throw new AccessDeniedException("Workspace access denied");
        // A membership can change while this transaction waits for another workspace writer.
        var row = write ? scope(workspace,actor,false) : rows.getFirst();
        if (write && Boolean.TRUE.equals(row.get("archived"))) throw new IllegalArgumentException("Workspace is archived");
        return row;
    }

    private void manage(long workspace, long actor, boolean ownerOnly) {
        Object role = scope(workspace,actor,true).get("access_role");
        if (!"OWNER".equals(role) && (ownerOnly || !"ADMIN".equals(role)))
            throw new AccessDeniedException("Workspace management permission required");
    }

    public void auditExport(long workspace,long actor,String action,long target,String detail){
        AuditTrail.workspace(db,workspace,actor,action,"WORKSPACE_REPORT",target,"SUCCESS",detail,null,null,null);
    }
    public void audit(long workspace,long actor,String action,String type,long target) {
        AuditTrail.workspace(db,workspace,actor,action,type,target,"SUCCESS",null,null,null,null);
    }

    public long create(long actor, Profile form) {
        long id = db.insert("""
            INSERT INTO workspace(owner_id,name,kind,locale,currency,contact,address) VALUES(?,?,?,?,?,?,?)
            """,actor,Rules.text(form.name,160),Rules.choice(form.kind,"FAMILY","BUSINESS"),
            Rules.choice(form.locale,"en","km"),Rules.choice(form.currency,"USD","KHR"),
            Rules.optional(form.contact,240),Rules.optional(form.address,400));
        audit(id,actor,"CREATED","WORKSPACE",id);
        ScopedSettings.remember(db,"WORKSPACE",id,actor,"locale",form.locale);
        return id;
    }

    public void edit(long id, long actor, Profile form) {
        manage(id,actor,false);
        var before=db.one("SELECT locale,currency FROM workspace WHERE id=?",id);
        db.update("UPDATE workspace SET name=?,locale=?,currency=?,contact=?,address=? WHERE id=?",
            Rules.text(form.name,160),Rules.choice(form.locale,"en","km"),Rules.choice(form.currency,"USD","KHR"),
            Rules.optional(form.contact,240),Rules.optional(form.address,400),id);
        AuditTrail.workspace(db,id,actor,"PROFILE_UPDATED","WORKSPACE",id,"SUCCESS",null,before,Map.of("locale",form.locale,"currency",form.currency),null);
        ScopedSettings.remember(db,"WORKSPACE",id,actor,"locale",form.locale);
    }
    public void branding(long id,long actor,String brand,String business,boolean remove,
            org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        manage(id,actor,false);
        var space=scope(id,actor,true);
        if (!"BUSINESS".equals(space.get("kind")) && business!=null && !business.isBlank())
            throw new IllegalArgumentException("Business details require a business workspace.");
        PrivateImageService.Upload image=file==null || file.isEmpty() ? null : PrivateImageService.decode(file);
        if (remove && image!=null) throw new IllegalArgumentException("Choose either a replacement image or removal.");
        db.update("""
            INSERT INTO workspace_brand_profile(workspace_id,brand_name,business_note,logo,media_type) VALUES(?,?,?,?,?)
            ON CONFLICT(workspace_id) DO UPDATE SET brand_name=excluded.brand_name,business_note=excluded.business_note,
                logo=CASE WHEN ? THEN NULL ELSE coalesce(excluded.logo,workspace_brand_profile.logo) END,
                media_type=CASE WHEN ? THEN NULL ELSE coalesce(excluded.media_type,workspace_brand_profile.media_type) END
            """,id,Rules.optional(brand,160),Rules.optional(business,400),image==null?null:image.bytes(),
            image==null?null:image.type(),remove,remove);
        audit(id,actor,"BRANDING_UPDATED","WORKSPACE",id);
    }

    private static String invitationCode() {
        byte[] bytes=new byte[32];
        INVITATION_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    public String invite(long id, long actor, String email, String role) {
        manage(id,actor,true);
        email=PlatformService.email(email);
        if (db.exists("""
            SELECT u.id FROM app_user u JOIN workspace w ON w.id=? LEFT JOIN workspace_member m
            ON m.workspace_id=w.id AND m.user_id=u.id WHERE u.email=? AND (w.owner_id=u.id OR m.user_id IS NOT NULL)
            """,id,email)) throw new IllegalArgumentException("Already a workspace member");
        db.update("UPDATE workspace_invite SET status='REVOKED' WHERE workspace_id=? AND email=? AND status='PENDING'",id,email);
        String code=invitationCode();
        long invite=db.insert("""
            INSERT INTO workspace_invite(workspace_id,email,role,invited_by,expires_at,token_digest) VALUES(?,?,?,?,now()+interval '7 days',?)
            """,id,email,Rules.choice(role,"ADMIN","MEMBER"),actor,IdentityService.digest(code));
        audit(id,actor,"INVITATION_CREATED","WORKSPACE_INVITATION",invite);
        return code;
    }

    public String reissue(long id,long actor,long invite) {
        manage(id,actor,true);
        String code=invitationCode();
        if(db.update("UPDATE workspace_invite SET token_digest=?,expires_at=now()+interval '7 days' WHERE id=? AND workspace_id=? AND status='PENDING'",
                IdentityService.digest(code),invite,id)!=1) throw new IllegalArgumentException("No pending invitation");
        audit(id,actor,"INVITATION_REISSUED","WORKSPACE_INVITATION",invite);
        return code;
    }
    public void respond(long invite,long actor,boolean accept,String code) {
        if(code==null || !code.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("Invitation unavailable");
        String digest=IdentityService.digest(code);
        // Acquire the workspace lock before the invitation lock, just as issue/revoke do.
        var workspace=db.rows("""
            SELECT w.id FROM workspace w JOIN workspace_invite i ON i.workspace_id=w.id
            JOIN app_user u ON u.email=i.email WHERE i.id=? AND u.id=? AND u.enabled AND u.verified_at IS NOT NULL
            AND i.status='PENDING' AND i.expires_at>now() AND i.token_digest=? AND NOT w.archived FOR UPDATE OF w
            """,invite,actor,digest);
        if(workspace.isEmpty()) throw new IllegalArgumentException("Invitation unavailable");
        var row = db.one("""
            SELECT i.* FROM workspace_invite i JOIN app_user u ON u.email=i.email AND u.enabled
            JOIN workspace w ON w.id=i.workspace_id WHERE i.id=? AND u.id=? AND u.verified_at IS NOT NULL AND i.status='PENDING'
            AND i.expires_at>now() AND NOT w.archived AND i.token_digest=?
            FOR UPDATE OF i FOR SHARE OF u
            """,invite,actor,digest);
        long id=((Number)row.get("workspace_id")).longValue();
        if (accept) db.update("INSERT INTO workspace_member(workspace_id,user_id,role) VALUES(?,?,?)",
            id,actor,row.get("role"));
        db.update("UPDATE workspace_invite SET status=? WHERE id=?",accept?"ACCEPTED":"DECLINED",invite);
        AuditTrail.workspace(db,id,actor,accept?"INVITATION_ACCEPTED":"INVITATION_DECLINED","WORKSPACE_INVITATION",invite,accept?"SUCCESS":"REJECTED",null,Map.of("status","PENDING"),Map.of("status",accept?"ACCEPTED":"DECLINED"),null);
    }

    public void revoke(long id, long actor, long invite) {
        manage(id,actor,true);
        if(db.update("UPDATE workspace_invite SET status='REVOKED' WHERE id=? AND workspace_id=? AND status='PENDING'",invite,id)!=1)
            throw new IllegalArgumentException("No pending invitation");
        AuditTrail.workspace(db,id,actor,"INVITATION_REVOKED","WORKSPACE_INVITATION",invite,"CANCELLED",null,Map.of("status","PENDING"),Map.of("status","REVOKED"),null);
    }

    public void member(long id, long actor, long member, String action) {
        manage(id,actor,true);
        var before=db.one("SELECT role,family_history FROM workspace_member WHERE workspace_id=? AND user_id=? FOR UPDATE",id,member);
        int rows=switch (Rules.choice(action,"REMOVE","ALLOW_HISTORY","REVOKE_HISTORY","MAKE_ADMIN","MAKE_MEMBER")) {
            case "REMOVE" -> db.update("DELETE FROM workspace_member WHERE workspace_id=? AND user_id=?",id,member);
            case "MAKE_ADMIN","MAKE_MEMBER" -> db.update("UPDATE workspace_member SET role=? WHERE workspace_id=? AND user_id=?",
                action.equals("MAKE_ADMIN")?"ADMIN":"MEMBER",id,member);
            default -> db.update("UPDATE workspace_member SET family_history=? WHERE workspace_id=? AND user_id=?",
                action.equals("ALLOW_HISTORY"),id,member);
        };
        if(rows!=1) throw new IllegalArgumentException("Member unavailable");
        if("REMOVE".equals(action)) {
            db.update("UPDATE workspace_transfer SET status='REVOKED' WHERE workspace_id=? AND recipient=? AND status='PENDING'",id,member);
            db.update("UPDATE workspace_invite SET status='REVOKED' WHERE workspace_id=? AND email=(SELECT email FROM app_user WHERE id=?) AND status='PENDING'",id,member);
        }
        var after="REMOVE".equals(action)?null:db.one("SELECT role,family_history FROM workspace_member WHERE workspace_id=? AND user_id=?",id,member);
        AuditTrail.workspaceMember(db,id,actor,action,member,before,after);
    }

    public void transfer(long id,long actor,long recipient,String password) {
        manage(id,actor,true);
        if(db.exists("SELECT id FROM workspace WHERE id=? AND kind='PERSONAL'",id))
            throw new IllegalArgumentException("Personal workspaces stay with their account");
        var user=db.one("SELECT password_hash FROM app_user WHERE id=? AND enabled",actor);
        if(!passwords.matches(password,(String)user.get("password_hash"))) throw new IllegalArgumentException("Confirm your current password");
        db.one("SELECT m.user_id FROM workspace_member m JOIN app_user u ON u.id=m.user_id AND u.enabled WHERE workspace_id=? AND user_id=?",id,recipient);
        db.update("UPDATE workspace_transfer SET status='REVOKED' WHERE workspace_id=? AND status='PENDING'",id);
        long key=db.insert("""
            INSERT INTO workspace_transfer(workspace_id,requested_by,recipient,expires_at) VALUES(?,?,?,now()+interval '48 hours')
            """,id,actor,recipient);
        AuditTrail.workspace(db,id,actor,"TRANSFER_PROPOSED","WORKSPACE_TRANSFER",key,"SUCCESS",null,Map.of("owner_id",actor),Map.of("recipient_id",recipient,"status","PENDING"),null);
    }
    public void decideTransfer(long id,long actor,long transfer,String decision) {
        var workspace=scope(id,actor,true);
        var row=db.one("""
            SELECT * FROM workspace_transfer WHERE workspace_id=? AND id=? AND status='PENDING' AND expires_at>now() FOR UPDATE
            """,id,transfer);
        long owner=((Number)workspace.get("owner_id")).longValue();
        String status=Rules.choice(decision,"ACCEPTED","DECLINED","REVOKED");
        if(status.equals("REVOKED")?owner!=actor:((Number)row.get("recipient")).longValue()!=actor)
            throw new AccessDeniedException("Transfer decision denied");
        if(owner!=((Number)row.get("requested_by")).longValue()) throw new IllegalArgumentException("Ownership has changed");
        if(status.equals("ACCEPTED")) {
            db.update("DELETE FROM workspace_member WHERE workspace_id=? AND user_id=?",id,actor);
            db.update("UPDATE workspace SET owner_id=? WHERE id=?",actor,id);
            db.update("INSERT INTO workspace_member(workspace_id,user_id,role) VALUES(?,?,'ADMIN')",id,owner);
        }
        db.update("UPDATE workspace_transfer SET status=? WHERE id=?",status,transfer);
        AuditTrail.workspace(db,id,actor,"TRANSFER_"+status,"WORKSPACE_TRANSFER",transfer,
                status.equals("DECLINED")?"REJECTED":status.equals("REVOKED")?"CANCELLED":"SUCCESS",null,
                Map.of("owner_id",owner,"status","PENDING"),Map.of("owner_id",status.equals("ACCEPTED")?actor:owner,"status",status),null);
    }

    public void archive(long id, long actor) {
        manage(id,actor,true);
        if(db.exists("SELECT id FROM workspace WHERE id=? AND kind='PERSONAL'",id))
            throw new IllegalArgumentException("Keep your personal workspace available for new events");
        if(db.exists("SELECT id FROM wedding WHERE workspace_id=? AND status NOT IN ('COMPLETED','ARCHIVED','CANCELLED')",id))
            throw new IllegalArgumentException("Resolve the workspace's ongoing events before archiving");
        for (var event:db.rows("SELECT id FROM wedding WHERE workspace_id=? ORDER BY id FOR UPDATE",id)) {
            if (weddings.blockers((Long)event.get("id")).values().stream().anyMatch(n->((Number)n).longValue()!=0))
                throw new IllegalArgumentException("Resolve outstanding financial operations before archiving this workspace.");
        }
        if (db.exists("WITH "+ReviewProjection.RECORDS+"""
                SELECT 1 FROM records r JOIN wedding w ON w.id=r.event_id
                WHERE w.workspace_id=? AND r.state IN ('PENDING','CHANGES_REQUESTED')
                  AND r.type IN ('BUDGET','EXPENSE') LIMIT 1
                """,id))
            throw new IllegalArgumentException("Resolve outstanding financial operations before archiving this workspace.");
        db.update("UPDATE workspace SET archived=true WHERE id=?",id);
        AuditTrail.workspace(db,id,actor,"ARCHIVED","WORKSPACE",id,"SUCCESS",null,Map.of("archived",false),Map.of("archived",true),null);
    }

    public long duplicate(long event,long actor,String name,LocalDate date) {
        var template=weddings.lock(event,actor,"OWNER");
        long workspace=((Number)template.get("workspace_id")).longValue();
        var form=new EventForm(workspace,(String)template.get("ceremony_code"),name,(String)template.get("bride"),
            (String)template.get("groom"),(String)template.get("host_name"),(String)template.get("venue"),date,template.get("fx").toString());
        long id=createEvent(actor,form);
        db.update("""
            UPDATE wedding w SET accept_usd=s.accept_usd,accept_khr=s.accept_khr,base_currency=s.base_currency,
            event_locale=s.event_locale,block_over_budget=s.block_over_budget,scheduled_stations=s.scheduled_stations,
            host_label_en=s.host_label_en,host_label_km=s.host_label_km,show_seating=s.show_seating,show_invitations=s.show_invitations
            FROM wedding s WHERE s.id=? AND w.id=?
            """,event,id);
        db.update("DELETE FROM event_required_field WHERE event_id=?",id);
        db.update("INSERT INTO event_required_field(event_id,field_id) SELECT ?,field_id FROM event_required_field WHERE event_id=?",id,event);
        db.update("INSERT INTO guest_group(event_id,name,name_km,side,description,display_order) SELECT ?,name,name_km,side,description,display_order FROM guest_group WHERE event_id=? AND NOT archived",id,event);
        db.update("""
            INSERT INTO invitation_draft(event_id,heading,message,venue,scheduled,deadline,theme,start_time,accent)
            SELECT ?,d.heading,d.message,d.venue,d.scheduled+(CAST(? AS date)-w.event_date),
                d.deadline+(CAST(? AS date)-w.event_date),d.theme,d.start_time,d.accent
            FROM invitation_draft d JOIN wedding w ON w.id=d.event_id WHERE d.event_id=?
            """,id,date,date,event);
        weddings.auditTarget(id,actor,"CEREMONY_DUPLICATED","Configuration and guest groups from "+event,"EVENT",id);
        return id;
    }

    public long createEvent(long actor, EventForm form) {
        long workspace=form.workspace==null ? ((Number)db.one(
            "SELECT id FROM workspace WHERE owner_id=? AND kind='PERSONAL'",actor).get("id")).longValue() : form.workspace;
        manage(workspace,actor,false);
        String code=form.ceremony==null?"WEDDING":form.ceremony;
        var type=db.one("SELECT name_en FROM ceremony_type WHERE code=? AND active FOR SHARE",code);
        long id;
        if ("WEDDING".equals(code)) {
            id=weddings.createInWorkspace(workspace,actor,form.name,form.bride,form.groom,form.venue,form.date,form.fx);
        } else {
            if(form.date==null) throw new IllegalArgumentException("Ceremony date required");
            id=db.insert("""
                INSERT INTO wedding(owner_id,workspace_id,name,bride,groom,host_name,venue,event_date,fx,ceremony_code,ceremony_label)
                VALUES(?,?,?,'','',?,?,?,?,?,?)
                """,actor,workspace,Rules.text(form.name,160),Rules.text(form.host,160),Rules.text(form.venue,240),
                form.date,Rules.rate(form.fx),code,type.get("name_en"));
            db.insert("INSERT INTO event_rate_history(event_id,fx,changed_by,source) VALUES(?,?,?,?)",id,Rules.rate(form.fx),actor,"Ceremony setup");
            db.insert("INSERT INTO station(event_id,name) VALUES(?,?)",id,"Main reception");
            weddings.auditTarget(id,actor,"CEREMONY_CREATED",code,"EVENT",id);
        }
        audit(workspace,actor,"EVENT_CREATED","EVENT",id);
        return id;
    }
}
