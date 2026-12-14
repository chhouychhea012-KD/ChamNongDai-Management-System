package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GuestDirectoryService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    public GuestDirectoryService(Store db,Access access,WeddingService weddings) {this.db=db;this.access=access;this.weddings=weddings;}
    public record DetailsForm(String alternateName,String address,String company,String note,Long relationship) {}
    public Map<String,Object> detail(long event,long actor,long guest) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION","CASHIER","FINANCE","VIEWER");
        String role=access.eventRole(event,actor);
        boolean privateProfile=Set.of("OWNER","MANAGER","RECEPTION").contains(role);
        boolean readAll=access.permitted(event,actor,"gift.read.all");
        boolean readGifts=readAll || role.equals("CASHIER");
        var gifts=readGifts ? db.rows("SELECT id,created_at FROM effective_gift WHERE event_id=? AND guest_id=? AND (? OR created_by=?) ORDER BY id DESC",event,guest,readAll,actor) : List.of();
        var profile=db.one("""
                SELECT g.*,gg.name group_name,r.label relationship FROM guest g
                LEFT JOIN guest_group gg ON gg.id=g.group_id AND gg.event_id=g.event_id
                LEFT JOIN guest_relationship r ON r.id=g.relationship_id AND r.event_id=g.event_id
                WHERE g.id=? AND g.event_id=?
                """,guest,event);
        if(!privateProfile) {
            var publicFields=new HashMap<String,Object>();
            for(String key:List.of("id","name","invited","attended","side","group_name","archived")) publicFields.put(key,profile.get(key));
            return Map.of("guest",publicFields,"privateProfile",false,"readGifts",readGifts,"gifts",gifts);
        }
        return Map.of("guest",profile,"privateProfile",true,"readGifts",readGifts,"gifts",gifts,"relationships",db.rows("SELECT id,label,name_km FROM guest_relationship WHERE event_id=? ORDER BY label,id",event),
                "attendance",db.rows("SELECT h.before_count,h.after_count,h.reason,h.created_at,u.display_name FROM attendance_history h JOIN app_user u ON u.id=h.actor_id WHERE h.event_id=? AND h.guest_id=? ORDER BY h.id DESC",event,guest),
                "responses",db.rows("SELECT h.response,h.party_count,h.created_at FROM rsvp_history h JOIN personal_invitation i ON i.id=h.invitation_id WHERE i.event_id=? AND i.guest_id=? ORDER BY h.id DESC",event,guest));
    }
    private void editable(long event,long actor,String... roles) {weddings.state(weddings.lock(event,actor,roles),"DRAFT","PREPARING","READY","ACTIVE");}
    public void details(long event,long actor,long guest,DetailsForm form) {
        editable(event,actor,"OWNER","MANAGER","RECEPTION");
        if(form.relationship()!=null) db.one("SELECT id FROM guest_relationship WHERE id=? AND event_id=?",form.relationship(),event);
        var before=db.one("SELECT relationship_id FROM guest WHERE event_id=? AND id=?",event,guest);
        if(db.update("UPDATE guest SET alternate_name=?,address=?,company=?,guest_note=?,relationship_id=? WHERE event_id=? AND id=? AND NOT archived",
                Rules.optional(form.alternateName(),160),Rules.optional(form.address(),240),Rules.optional(form.company(),120),Rules.optional(form.note(),500),form.relationship(),event,guest)!=1)
            throw new IllegalArgumentException("Guest is unavailable.");
        AuditTrail.record(db,event,actor,"GUEST_PROFILE_UPDATED","Private profile updated","GUEST",guest,"SUCCESS",before,java.util.Collections.singletonMap("relationship_id",form.relationship()),null);
    }
    public long walkIn(long event,long actor,String name,String side,int count,boolean duplicate,String reason) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","CASHIER","RECEPTION"),"ACTIVE");
        if(count<1) throw new IllegalArgumentException("Enter the number of arriving people.");
        long id=weddings.guest(event,actor,null,name,null,side,null,0,duplicate,reason);
        weddings.attendance(event,actor,id,count,0L,"Walk-in");
        return id;
    }
    public long walkInForRecording(long event,long actor,String name,String side,int count,boolean duplicate,String reason) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","CASHIER"),"ACTIVE");
        if(count==0) return weddings.guest(event,actor,null,name,null,side,null,0,duplicate,reason);
        return walkIn(event,actor,name,side,count,duplicate,reason);
    }
    public Map<String,Object> attendance(long event,long actor,String side,Long group,Long staff,java.time.LocalDate date,int page) {
        access.require(event,actor,"OWNER","MANAGER","CASHIER","RECEPTION");
        if(!side.isEmpty()) Rules.choice(side,"BRIDE","GROOM","SHARED");
        if(page<1) throw new IllegalArgumentException("Invalid page.");
        long groupId=group==null?0:group,staffId=staff==null?0:staff;
        java.sql.Date day=date==null?null:java.sql.Date.valueOf(date);
        return Map.of("summary",db.one("""
                    SELECT count(*) households,coalesce(sum(invited),0) invited,coalesce(sum(attended),0) attended,
                    round(100.0*sum(attended)/nullif(sum(invited),0),1) rate FROM guest WHERE event_id=? AND NOT archived
                    """,event), "directory",attendanceRows(event,side,groupId,staffId,day,51,((long)page-1)*50),
                    "groups",db.rows("SELECT id,name FROM guest_group WHERE event_id=? ORDER BY name",event),
                    "staffList",db.rows("SELECT DISTINCT u.id,u.display_name FROM attendance_history h JOIN app_user u ON u.id=h.actor_id WHERE h.event_id=? ORDER BY u.display_name,u.id",event));
    }
    private List<Map<String,Object>> attendanceRows(long event,String side,long groupId,long staffId,java.sql.Date day,Integer limit,long offset) {
        return db.rows("""
                    SELECT g.id,g.name,g.side,gg.name group_name,u.display_name,h.created_at,h.before_count,h.after_count
                    FROM attendance_history h JOIN guest g ON g.id=h.guest_id AND g.event_id=h.event_id
                    JOIN app_user u ON u.id=h.actor_id LEFT JOIN guest_group gg ON gg.id=g.group_id
                    WHERE h.event_id=? AND (?='' OR g.side=?) AND (?=0 OR gg.id=?) AND (?=0 OR u.id=?)
                    AND (CAST(? AS date) IS NULL OR (h.created_at AT TIME ZONE 'Asia/Phnom_Penh')::date=?) ORDER BY h.id DESC LIMIT ? OFFSET ?
                    """,event,side,side,groupId,groupId,staffId,staffId,day,day,limit,offset);
    }
    public String attendanceCsv(long event,long actor,String side,Long group,Long staff,java.time.LocalDate date) {
        weddings.lock(event,actor,"OWNER","MANAGER","RECEPTION");
        if(!side.isEmpty()) Rules.choice(side,"BRIDE","GROOM","SHARED");
        var rows=attendanceRows(event,side,group==null?0:group,staff==null?0:staff,date==null?null:java.sql.Date.valueOf(date),null,0);
        var csv=new StringBuilder("\uFEFFguest,side,group,staff,recorded,previous,actual\r\n");
        for(var row:rows) {
            var cells=List.of("name","side","group_name","display_name","created_at","before_count","after_count").stream().map(key->GuestTransferService.csv(row.get(key))).toList();
            csv.append(String.join(",",cells)).append("\r\n");
        }
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        weddings.audit(event,actor,"ATTENDANCE_EXPORTED",ExportAudit.detail("ATTENDANCE","CSV",rows.size(),new ExportAudit.Attendance(side,group,staff,date)));return csv.toString();
    }
    public void relationship(long event,long actor,String label) {
        editable(event,actor,"OWNER","MANAGER");
        long relationship=db.insert("INSERT INTO guest_relationship(event_id,label) VALUES(?,?)",event,Rules.text(label,100));
        weddings.auditTarget(event,actor,"GUEST_RELATIONSHIP_CREATED","Added relationship label","GUEST_RELATIONSHIP",relationship);
    }
    public List<Map<String,Object>> groups(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        return db.rows("""
                SELECT gg.id,gg.name,gg.name_km,gg.side,gg.display_order,gg.archived,gg.description,count(g.id) households,
                       coalesce(sum(g.invited),0) invited,coalesce(sum(g.attended),0) attended
                FROM guest_group gg LEFT JOIN guest g ON g.event_id=gg.event_id AND g.group_id=gg.id AND NOT g.archived
                WHERE gg.event_id=? GROUP BY gg.id ORDER BY gg.archived,gg.display_order,gg.name,gg.id
                """,event);
    }
    public List<Map<String,Object>> groupFinancials(long event,long actor) {
        access.permission(event,actor,"gift.read.all");
        return db.rows("""
                SELECT f.group_label name,sum(l.amount) FILTER(WHERE l.currency='USD') usd,
                       sum(l.amount) FILTER(WHERE l.currency='KHR') khr
                FROM ledger_entry l JOIN payment p ON p.id=l.payment_id AND p.event_id=l.event_id
                JOIN effective_gift f ON f.id=p.gift_id AND f.event_id=p.event_id
                WHERE l.event_id=? GROUP BY f.group_label ORDER BY f.group_label NULLS LAST
                """,event);
    }
    public record GroupSettings(String description,String nameKm,String side,int displayOrder,boolean archived) {}
    public void setGroup(long event,long actor,long group,GroupSettings form) {
        editable(event,actor,"OWNER","MANAGER");
        String side=Rules.optional(form.side(),10);
        if(side!=null) Rules.choice(side,"BRIDE","GROOM","SHARED");
        String snapshot="SELECT side,archived FROM guest_group WHERE event_id=? AND id=?";
        var before=db.one(snapshot,event,group);
        if(db.update("UPDATE guest_group SET description=?,name_km=?,side=?,display_order=?,archived=? WHERE event_id=? AND id=?",Rules.optional(form.description(),240),
                Rules.optional(form.nameKm(),120),side,Rules.count(form.displayOrder()),form.archived(),event,group)!=1)
            throw new IllegalArgumentException("Group is unavailable.");
        AuditTrail.record(db,event,actor,"GUEST_GROUP_UPDATED","Group settings updated","GUEST_GROUP",group,"SUCCESS",before,db.one(snapshot,event,group),null);
    }
    public record BulkPreview(long event,long actor,String action,Long group,String name,List<Map<String,Object>> records,java.time.Instant expiry,UUID key) {}
    public BulkPreview previewBulk(long event,long actor,String action,Long group,List<Long> selected) {
        editable(event,actor,"OWNER","MANAGER");
        Rules.choice(action,"GROUP","ARCHIVE","RESTORE");
        if(!action.equals("GROUP")) group=null;
        if(selected==null || selected.isEmpty() || selected.size()>50) throw new IllegalArgumentException("Select from 1 to 50 guests.");
        String name=group==null?"Unassigned":(String)db.one("SELECT name FROM guest_group WHERE event_id=? AND id=? AND NOT archived",event,group).get("name");
        var records=new ArrayList<Map<String,Object>>();
        for(long id:new LinkedHashSet<>(selected)) records.add(db.one("""
                SELECT g.id,g.name,g.archived,g.group_id,gg.name group_name FROM guest g LEFT JOIN guest_group gg ON gg.id=g.group_id
                WHERE g.event_id=? AND g.id=?
                """,event,id));
        if(records.stream().anyMatch(row->!Objects.equals(row.get("archived"),action.equals("RESTORE"))))
            throw new IllegalArgumentException("Select guests with the matching directory status.");
        return new BulkPreview(event,actor,action,group,name,List.copyOf(records),java.time.Instant.now().plusSeconds(600),UUID.randomUUID());
    }
    public void commitBulk(long event,long actor,BulkPreview preview) {
        editable(event,actor,"OWNER","MANAGER");
        if(preview.event()!=event || preview.actor()!=actor || java.time.Instant.now().isAfter(preview.expiry()))
            throw new IllegalArgumentException("Preview is no longer available.");
        if(preview.group()!=null) db.one("SELECT id FROM guest_group WHERE event_id=? AND id=? AND NOT archived",event,preview.group());
        for(var row:preview.records()) {
            if(!preview.action().equals("GROUP")) {
                long guest=((Number)row.get("id")).longValue();
                if(!db.exists("SELECT id FROM guest WHERE event_id=? AND id=? AND archived=?",event,guest,row.get("archived")))
                    throw new IllegalArgumentException("Directory status changed. Review a fresh preview.");
                weddings.archiveGuest(event,actor,guest,preview.action().equals("ARCHIVE"));
                continue;
            }
            if(db.update("UPDATE guest SET group_id=? WHERE id=? AND event_id=? AND NOT archived AND group_id IS NOT DISTINCT FROM ?",preview.group(),row.get("id"),event,row.get("group_id"))!=1)
                throw new IllegalArgumentException("Group assignment changed. Review a fresh preview.");
            AuditTrail.record(db,event,actor,"GUEST_GROUP_ASSIGNED","Group assignment changed","GUEST",row.get("id"),"SUCCESS",
                    java.util.Collections.singletonMap("group_id",row.get("group_id")),java.util.Collections.singletonMap("group_id",preview.group()),null);
        }
        AuditTrail.record(db,event,actor,preview.action().equals("GROUP")?"GUEST_GROUP_BULK_UPDATED":"GUEST_STATUS_BULK_UPDATED",preview.action(),"GUEST_BULK_OPERATION",preview.key(),"SUCCESS",null,Map.of("count",preview.records().size()),null);
    }
    public void defaults(long event,long actor) {
        editable(event,actor,"OWNER","MANAGER");
        SettingsGovernance.addGroups(db,event);
        weddings.auditTarget(event,actor,"GUEST_GROUP_DEFAULTS","Applied default group names","EVENT",event);
    }
}
