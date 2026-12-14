package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class InvitationService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    private final AccountMail mail;
    private final InvitationPaymentInstructions instructions;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId VENUE_TIME = ZoneId.of("Asia/Phnom_Penh");

    public InvitationService(Store db, WeddingService weddings, Access access,AccountMail mail,InvitationPaymentInstructions instructions) {
        this.instructions=instructions;
        this.mail=mail;
        this.db = db;
        this.weddings = weddings;
        this.access = access;
    }

    private void editable(long event, long actor, String... roles) {
        weddings.state(weddings.lock(event,actor,roles),"DRAFT","PREPARING","READY","ACTIVE");
    }

    public record PageForm(String heading, String message, String venue, LocalDate scheduled, LocalDate deadline, String theme, List<UUID> photos,String photoConsent,String hosts,java.time.LocalTime startTime,String accent,String publicStory,Boolean storyConsent) {
        public PageForm {
            theme=theme==null?"CLASSIC":Rules.choice(theme,"CLASSIC","GARDEN");
            hosts=Rules.optional(hosts,240);
            accent=accent==null?"THEME":Rules.choice(accent,"THEME","PLUM","FOREST","INDIGO");
            publicStory=Boolean.TRUE.equals(storyConsent)?Rules.text(publicStory,1200):null;
        }
        public PageForm(String heading,String message,String venue,LocalDate scheduled,LocalDate deadline,String theme,List<UUID> photos,String photoConsent,String hosts,java.time.LocalTime startTime,String accent) {
            this(heading,message,venue,scheduled,deadline,theme,photos,photoConsent,hosts,startTime,accent,null,false);
        }
        public PageForm(String heading,String message,String venue,LocalDate scheduled,LocalDate deadline,String theme,List<UUID> photos,String photoConsent) {
            this(heading,message,venue,scheduled,deadline,theme,photos,photoConsent,null,null,null);
        }
        public PageForm(String heading,String message,String venue,LocalDate scheduled,LocalDate deadline) {this(heading,message,venue,scheduled,deadline,"CLASSIC",List.of(),null);}
    }
    public record ResponseForm(String response, int people, String note) {}

    public Map<String,Object> dashboard(long event, long actor, String status, String search, int page) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        if (!status.isBlank()) Rules.choice(status,"PENDING","ACCEPTED","DECLINED","CANCELLED");
        if (page < 1) throw new IllegalArgumentException("Invalid page");
        var pages = db.rows("SELECT * FROM invitation_page WHERE event_id=?",event);
        Map<String,Object> view = new HashMap<>();
        view.put("mailReady",mail.available());view.put("deliveryKey",UUID.randomUUID());
        String language="km".equals(org.springframework.context.i18n.LocaleContextHolder.getLocale().getLanguage())?"km":"en";
        view.put("inviteCopy",AccountMail.invitationCopy(false,language));view.put("reminderCopy",AccountMail.invitationCopy(true,language));
        view.put("publication",pages.isEmpty() ? null : pages.getFirst());
        String role=access.eventRole(event,actor);
        boolean manager=Set.of("OWNER","MANAGER").contains(role);
        view.put("canPublishBank",role.equals("OWNER") && instructions.available());
        view.put("destinations",role.equals("OWNER") && instructions.available()?instructions.accounts(event,actor):List.of());
        List<Map<String,Object>> drafts=manager ? db.rows("SELECT * FROM invitation_draft WHERE event_id=?",event) : List.of();
        var editor=drafts.isEmpty() ? (pages.isEmpty()?null:pages.getFirst()) : drafts.getFirst();
        view.put("editor",editor);
        if(editor!=null) view.put("previewDays",java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(VENUE_TIME),((java.sql.Date)editor.get("scheduled")).toLocalDate()));
        view.put("photoConsent",manager ? db.rows("SELECT consent FROM invitation_draft_image WHERE event_id=? ORDER BY position LIMIT 1",event).stream().map(row->row.get("consent")).findFirst().orElse("") : "");
        view.put("galleryChoices",manager?db.rows("""
                SELECT f.id,f.caption,d.position IS NOT NULL selected,d.consent
                FROM private_image f LEFT JOIN invitation_draft_image d ON d.event_id=f.event_id AND d.image_id=f.id
                WHERE f.event_id=? AND f.kind='PROFILE' AND f.target_id=? AND f.removed_at IS NULL ORDER BY f.created_at,f.id
                """,event,event):List.of());
        view.put("summary",db.one("""
                SELECT count(*) households,count(*) FILTER (WHERE EXISTS (SELECT 1 FROM invitation_delivery d
                           WHERE d.event_id=i.event_id AND d.guest_id=i.guest_id AND d.kind='INVITE'
                           AND d.status='SUBMITTED' AND d.created_at>=i.created_at)) submitted,
                       count(*) FILTER (WHERE acknowledged_at IS NOT NULL) acknowledged,count(*) FILTER (WHERE response IN ('ACCEPTED','DECLINED')) replied,
                       coalesce(sum(party_count) FILTER (WHERE response='ACCEPTED'),0) people,
                       round(100.0*count(*) FILTER (WHERE response IN ('ACCEPTED','DECLINED'))/nullif(count(*),0),1) response_rate
                FROM personal_invitation i WHERE i.event_id=? AND NOT i.revoked
                """,event));
        view.put("directory",db.rows("""
                SELECT g.id,g.name,g.invited,i.id invitation_id,coalesce(i.response,'PENDING') response,
                       i.party_count,i.revoked,i.page_version,i.acknowledged_at,g.invitation_consent_at IS NOT NULL consented,
                       (SELECT d.status FROM invitation_delivery d WHERE d.event_id=g.event_id AND d.guest_id=g.id ORDER BY d.id DESC LIMIT 1) dispatch_status
                FROM guest g LEFT JOIN personal_invitation i ON i.event_id=g.event_id AND i.guest_id=g.id
                WHERE g.event_id=? AND NOT g.archived AND g.name ILIKE ?
                  AND (?='' OR coalesce(i.response,'PENDING')=?) ORDER BY g.name,g.id LIMIT 51 OFFSET ?
                """,event,"%"+search+"%",status,status,((long)page-1)*50));
        return view;
    }

    public void draft(long event,long actor,PageForm form) {
        editable(event,actor,"OWNER","MANAGER");
        PlanEntitlements.event(db,event,"invitations");
        if(form.scheduled()==null || form.deadline()==null || form.deadline().isAfter(form.scheduled()))
            throw new IllegalArgumentException("RSVP deadline must be on or before the ceremony date.");
        db.update("""
                INSERT INTO invitation_draft(event_id,heading,message,venue,scheduled,deadline,theme,hosts,start_time,accent)
                SELECT id,?,?,?,?,?,?,coalesce(?,nullif(host_name,''),nullif(concat_ws(' & ',nullif(bride,''),nullif(groom,'')),'')),
                    coalesce(cast(? AS time),(ceremony_start AT TIME ZONE 'Asia/Phnom_Penh')::time),? FROM wedding WHERE id=?
                ON CONFLICT(event_id) DO UPDATE SET heading=excluded.heading,message=excluded.message,venue=excluded.venue,
                scheduled=excluded.scheduled,deadline=excluded.deadline,theme=excluded.theme,hosts=excluded.hosts,start_time=excluded.start_time,accent=excluded.accent
                """,Rules.text(form.heading(),160),Rules.text(form.message(),1500),Rules.text(form.venue(),240),form.scheduled(),form.deadline(),form.theme(),form.hosts(),form.startTime(),form.accent(),event);
        db.update("UPDATE invitation_draft SET public_story=? WHERE event_id=?",form.publicStory(),event);
        draftPhotos(event,form);
    }
    private void draftPhotos(long event,PageForm form) {
        db.update("DELETE FROM invitation_draft_image WHERE event_id=?",event);
        List<UUID> selection=form.photos()==null?List.of():form.photos();
        if(selection.isEmpty()) return;
        if(selection.size()>6 || new HashSet<>(selection).size()!=selection.size()) throw new IllegalArgumentException("Select up to six different ceremony photos.");
        String consent=Rules.text(form.photoConsent(),240);
        int position=0;
        for(var photo:selection) {
            if(db.update("""
                INSERT INTO invitation_draft_image(event_id,image_id,position,consent)
                SELECT ?,id,?,? FROM private_image WHERE id=? AND event_id=? AND target_id=? AND kind='PROFILE' AND removed_at IS NULL
                """,event,++position,consent,photo,event,event)!=1) throw new IllegalArgumentException("One selected ceremony photo is unavailable.");
        }
    }
    public void publish(long event,long actor, PageForm form) {
        draft(event,actor,form);
        db.update("""
                INSERT INTO invitation_page(event_id,published,heading,message,venue,scheduled,deadline,theme,hosts,start_time,accent,public_story)
                SELECT event_id,true,heading,message,venue,scheduled,deadline,theme,hosts,start_time,accent,public_story FROM invitation_draft WHERE event_id=?
                ON CONFLICT(event_id) DO UPDATE SET published=true,
                version=invitation_page.version+1, heading=excluded.heading,message=excluded.message,
                venue=excluded.venue,scheduled=excluded.scheduled,deadline=excluded.deadline,theme=excluded.theme,
                hosts=excluded.hosts,start_time=excluded.start_time,accent=excluded.accent,public_story=excluded.public_story
                """,event);
        db.update("""
                INSERT INTO invitation_revision_image(event_id,version,image_id,caption,position,consent,approved_by)
                SELECT p.event_id,p.version,d.image_id,f.caption,d.position,d.consent,? FROM invitation_page p
                JOIN invitation_draft_image d ON d.event_id=p.event_id JOIN private_image f ON f.id=d.image_id
                WHERE p.event_id=? AND f.event_id=p.event_id AND f.kind='PROFILE' AND f.removed_at IS NULL
                """,actor,event);
        weddings.auditTarget(event,actor,"INVITATION_PUBLISHED","Invitation page version updated","INVITATION_PAGE",event);
    }
    public void unpublish(long event,long actor) {
        editable(event,actor,"OWNER","MANAGER");
        db.update("UPDATE invitation_page SET published=false WHERE event_id=?",event);
        weddings.auditTarget(event,actor,"INVITATION_UNPUBLISHED","All public links disabled","INVITATION_PAGE",event);
    }

    public String issue(long event,long actor,long guest) {
        editable(event,actor,"OWNER","MANAGER");
        PlanEntitlements.event(db,event,"invitations");
        var publication=db.one("SELECT version,scheduled FROM invitation_page WHERE event_id=? AND published",event);
        LocalDate date=((java.sql.Date)publication.get("scheduled")).toLocalDate();
        if (date.isBefore(LocalDate.now(VENUE_TIME))) throw new IllegalArgumentException("The ceremony date has passed.");
        db.one("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,guest);
        byte[] bytes=new byte[32];
        RANDOM.nextBytes(bytes);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
                INSERT INTO personal_invitation(event_id,guest_id,page_version,token_digest,checkin_digest,expires_at)
                VALUES(?,?,?,?,?,?) ON CONFLICT(event_id,guest_id) DO UPDATE SET
                page_version=excluded.page_version,token_digest=excluded.token_digest,checkin_digest=excluded.checkin_digest,expires_at=excluded.expires_at,
                revoked=false,created_at=now(),acknowledged_at=NULL
                """,event,guest,publication.get("version"),hash(token),digest(checkinCode(token)),java.sql.Timestamp.from(date.plusDays(1).atStartOfDay(VENUE_TIME).toInstant()));
        weddings.auditTarget(event,actor,"INVITATION_ISSUED","Guest "+guest,"GUEST",guest);
        return token;
    }
    public String prepareTelegram(long event,long actor,long guest) {
        String token=issue(event,actor,guest);
        weddings.auditTarget(event,actor,"INVITATION_TELEGRAM_PREPARED","Guest "+guest+" / staff confirmed permission","GUEST",guest);
        return token;
    }
    public void consent(long event,long actor,long guest,String email,String source,boolean agreed) {
        editable(event,actor,"OWNER","MANAGER");
        if(agreed) PlanEntitlements.event(db,event,"invitations");
        String address=agreed?PlatformService.email(email):null;
        String proof=agreed?Rules.text(source,200):null;
        if(db.update("""
                UPDATE guest SET invitation_email=?,invitation_consent_at=CASE WHEN ? THEN now() ELSE NULL END,
                invitation_consent_source=? WHERE event_id=? AND id=? AND NOT archived
                """,address,agreed,proof,event,guest)!=1) throw new IllegalArgumentException("Guest is unavailable.");
        weddings.auditTarget(event,actor,agreed?"INVITATION_CONSENT":"INVITATION_OPT_OUT","Guest "+guest,"GUEST",guest);
    }
    public record Delivery(long id,String recipient,String token) {}
    public Delivery prepareDelivery(long event,long actor,long guest,boolean reminder,UUID key) {
        editable(event,actor,"OWNER","MANAGER");
        if(!mail.available()) throw new IllegalArgumentException("Configure invitation email delivery first.");
        if(key==null) throw new IllegalArgumentException("Refresh the invitation list before sending.");
        String kind=reminder?"REMINDER":"INVITE";
        var previous=db.rows("SELECT id,guest_id,kind FROM invitation_delivery WHERE event_id=? AND actor_id=? AND request_key=?",event,actor,key);
        if(!previous.isEmpty()) {
            var old=previous.getFirst();
            if(!Objects.equals(old.get("guest_id"),guest) || !old.get("kind").equals(kind)) throw new IllegalArgumentException("Refresh the invitation list before sending.");
            return new Delivery(((Number)old.get("id")).longValue(),null,null);
        }
        var contact=db.one("SELECT invitation_email FROM guest WHERE event_id=? AND id=? AND NOT archived AND invitation_consent_at IS NOT NULL",event,guest);
        if(reminder && !db.exists("""
                SELECT i.id FROM personal_invitation i JOIN invitation_page p ON p.event_id=i.event_id
                WHERE i.event_id=? AND i.guest_id=? AND NOT i.revoked AND i.response='PENDING'
                AND p.deadline>=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date
                """,event,guest)) throw new IllegalArgumentException("Only unanswered invitations before their deadline can receive a reminder.");
        if(db.exists("SELECT id FROM invitation_delivery WHERE event_id=? AND guest_id=? AND created_at>now()-interval '10 minutes'",event,guest))
            throw new IllegalArgumentException("Allow ten minutes between invitation emails.");
        String token=issue(event,actor,guest);
        long id=db.insert("INSERT INTO invitation_delivery(event_id,guest_id,actor_id,request_key,kind) VALUES(?,?,?,?,?)",event,guest,actor,key,kind);
        return new Delivery(id,(String)contact.get("invitation_email"),token);
    }
    public void finishDelivery(long id,String status) {
        db.update("UPDATE invitation_delivery SET status=?,updated_at=now() WHERE id=? AND status='ATTEMPTING'",
            Rules.choice(status,"SUBMITTED","UNKNOWN","DEMO_MAILBOX"),id);
    }
    public void revoke(long event,long actor,long guest) {
        editable(event,actor,"OWNER","MANAGER");
        if(db.update("UPDATE personal_invitation SET revoked=true WHERE event_id=? AND guest_id=?",event,guest)!=1)
            throw new IllegalArgumentException("Invitation not found.");
        weddings.auditTarget(event,actor,"INVITATION_REVOKED","Guest "+guest,"GUEST",guest);
    }
    private static String hash(String token) {
        if(token==null || !token.matches("[A-Za-z0-9_-]{43}")) throw unavailable();
        return digest(token);
    }
    public static String checkinCode(String token) {return "CND-"+digest("check-in:"+token);}
    private static String digest(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII))); }
        catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    public long scan(long event,long actor,String code) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION","CASHIER");
        if(code==null || !code.matches("CND-[a-f0-9]{64}")) throw new IllegalArgumentException("Unrecognized check-in code.");
        var result=db.rows("""
                SELECT g.id FROM personal_invitation i JOIN invitation_page p ON p.event_id=i.event_id AND p.version=i.page_version
                JOIN guest g ON g.id=i.guest_id AND g.event_id=i.event_id JOIN wedding w ON w.id=i.event_id
                WHERE i.event_id=? AND i.checkin_digest=? AND NOT i.revoked AND i.expires_at>now()
                AND p.published AND NOT g.archived AND w.status='ACTIVE'
                """,event,digest(code));
        if(result.isEmpty()) throw new IllegalArgumentException("Check-in code is unavailable for this event.");
        return ((Number)result.getFirst().get("id")).longValue();
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static final String PUBLIC_QUERY = """
            SELECT i.id,i.event_id,i.page_version,i.guest_id,i.acknowledged_at,i.response,i.party_count,i.note,g.invitation_consent_at IS NOT NULL email_allowed,g.name,g.invited,p.heading,p.message,p.venue,p.scheduled,p.deadline,p.theme,p.stationery,p.hosts,p.start_time,p.accent,p.public_story
            FROM personal_invitation i JOIN guest g ON g.event_id=i.event_id AND g.id=i.guest_id
            JOIN invitation_page p ON p.event_id=i.event_id AND p.version=i.page_version
            JOIN wedding w ON w.id=i.event_id
            WHERE i.token_digest=? AND NOT i.revoked AND NOT g.archived AND p.published AND i.expires_at>now()
            AND w.status IN ('DRAFT','PREPARING','READY','ACTIVE')
            """;
    public Map<String,Object> visit(String token) {
        var matches=db.rows(PUBLIC_QUERY,hash(token));
        if(matches.isEmpty()) throw unavailable();
        return matches.getFirst();
    }
    public Map<String,Object> bankInstructions(String token) {
        var invite=visit(token);
        return instructions.forGuest(((Number)invite.get("event_id")).longValue(),((Number)invite.get("page_version")).intValue());
    }
    public List<Map<String,Object>> gallery(String token) {
        var invite=visit(token);
        return db.rows("""
                SELECT g.image_id,g.caption FROM invitation_revision_image g JOIN private_image f ON f.id=g.image_id AND f.event_id=g.event_id
                WHERE g.event_id=? AND g.version=? AND f.kind='PROFILE' AND f.removed_at IS NULL ORDER BY g.position
                """,invite.get("event_id"),invite.get("page_version"));
    }
    public Map<String,Object> photo(String token,UUID image) {
        var rows=db.rows("WITH permitted AS ("+PUBLIC_QUERY+") SELECT f.media_type,f.content FROM permitted p "+
                "JOIN invitation_revision_image g ON g.event_id=p.event_id AND g.version=p.page_version "+
                "JOIN private_image f ON f.id=g.image_id AND f.event_id=g.event_id "+
                "WHERE f.id=? AND f.kind='PROFILE' AND f.target_id=p.event_id AND f.removed_at IS NULL",hash(token),image);
        if(rows.isEmpty()) throw unavailable();return rows.getFirst();
    }
    public void acknowledge(String token) {
        var initial=visit(token);
        db.one("SELECT id FROM wedding WHERE id=? FOR UPDATE",initial.get("event_id"));
        var invite=visit(token);
        PlanEntitlements.event(db,(long)invite.get("event_id"),"invitations");
        if (db.update("UPDATE personal_invitation SET acknowledged_at=now() WHERE id=? AND acknowledged_at IS NULL",invite.get("id"))==1)
            AuditTrail.record(db,(Long)invite.get("event_id"),null,"INVITATION_RECEIVED","Recipient acknowledged invitation",
                    "PERSONAL_INVITATION",invite.get("id"),"SUCCESS",null,null,null);
    }
    public void unsubscribe(String token) {
        var initial=visit(token);
        db.one("SELECT id FROM wedding WHERE id=? FOR UPDATE",initial.get("event_id"));
        var invite=visit(token);
        db.update("UPDATE guest SET invitation_email=NULL,invitation_consent_at=NULL,invitation_consent_source=NULL WHERE event_id=? AND id=?",invite.get("event_id"),invite.get("guest_id"));
        db.update("INSERT INTO audit_log(event_id,action,detail,target_type,target_id,correlation_id) VALUES(?,'INVITATION_OPT_OUT',?,'GUEST',?,?)",invite.get("event_id"),"Guest "+invite.get("guest_id"),invite.get("guest_id").toString(),com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    public void respond(String token, ResponseForm response) {
        var initial=visit(token);
        db.one("SELECT id FROM wedding WHERE id=? FOR UPDATE",initial.get("event_id"));
        var invitation=visit(token);
        if(LocalDate.now(VENUE_TIME).isAfter(((java.sql.Date)invitation.get("deadline")).toLocalDate()))
            throw new IllegalArgumentException("The RSVP deadline has passed.");
        PlanEntitlements.event(db,(long)invitation.get("event_id"),"invitations");
        saveResponse(invitation,null,response);
    }
    public void staffResponse(long event,long actor,long guest, ResponseForm response) {
        editable(event,actor,"OWNER","MANAGER","RECEPTION");
        var invitation=db.one("""
                SELECT i.id,i.event_id,i.guest_id,i.response,i.party_count,i.note,g.invited FROM personal_invitation i
                JOIN guest g ON g.id=i.guest_id AND g.event_id=i.event_id
                WHERE i.event_id=? AND i.guest_id=? AND NOT i.revoked AND NOT g.archived
                """,event,guest);
        PlanEntitlements.event(db,event,"invitations");
        saveResponse(invitation,actor,response);
    }
    private void saveResponse(Map<String,Object> invitation,Long actor,ResponseForm form) {
        String status=Rules.choice(form.response(),"ACCEPTED","DECLINED","CANCELLED");
        int people=status.equals("ACCEPTED") ? form.people() : 0;
        if(status.equals("ACCEPTED") && (people<1 || people>((Number)invitation.get("invited")).intValue()))
            throw new IllegalArgumentException("Choose an attendee count within this invitation's party size.");
        String note=Rules.optional(form.note(),300);
        if(status.equals(invitation.get("response")) && Objects.equals(people,invitation.get("party_count")) && Objects.equals(note,invitation.get("note"))) return;
        db.update("UPDATE personal_invitation SET response=?,party_count=?,note=? WHERE id=?",status,people,note,invitation.get("id"));
        db.update("INSERT INTO rsvp_history(invitation_id,actor_id,response,party_count) VALUES(?,?,?,?)",invitation.get("id"),actor,status,people);
        AuditTrail.record(db,(Long)invitation.get("event_id"),actor,"RSVP_UPDATED",actor==null?"Recipient RSVP":"Staff RSVP",
                "GUEST",invitation.get("guest_id"),"SUCCESS",Map.of("status",invitation.get("response"),"count",invitation.get("party_count")),
                Map.of("status",status,"count",people),null);
    }
}
