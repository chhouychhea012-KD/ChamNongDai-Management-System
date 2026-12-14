package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventRoleService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    public EventRoleService(Store db,Access access,WeddingService weddings){this.db=db;this.access=access;this.weddings=weddings;}
    public Map<String,Object> list(long event,long actor) {
        access.require(event,actor,"OWNER");
        return Map.of("event",db.one("SELECT id,name,status FROM wedding WHERE id=?",event),
            "permissions",db.rows("SELECT * FROM event_read_permission ORDER BY code"),
            "roles",db.rows("""
                SELECT r.*,coalesce((SELECT string_agg(permission,', ' ORDER BY permission) FROM event_read_grant WHERE role_id=r.id),'') AS grants,
                    (SELECT count(*) FROM event_read_assignment WHERE role_id=r.id) AS assignments FROM event_read_role r
                    WHERE r.event_id=? ORDER BY r.name
                """,event),
            "members",db.rows("""
                SELECT u.id,u.display_name,a.role_id FROM event_member m JOIN app_user u ON u.id=m.user_id
                LEFT JOIN event_read_assignment a ON a.event_id=m.event_id AND a.user_id=m.user_id
                WHERE m.event_id=? AND m.role IN ('VIEWER','FAMILY_MEMBER') ORDER BY u.display_name,u.id
                """,event));
    }
    public Map<String,Object> preview(long event, long actor, Long member, String module) {
        access.require(event, actor, "OWNER");
        Rules.choice(module, "ALL", "GIFTS", "REPORTS");
        long selected = member == null ? actor : member;
        var people = db.rows("""
                SELECT u.id, u.display_name FROM app_user u JOIN wedding w ON w.id=?
                WHERE u.enabled AND u.lifecycle='ACTIVE' AND (w.owner_id=u.id OR EXISTS (
                    SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=u.id))
                ORDER BY u.display_name,u.id
                """, event);
        if (people.stream().noneMatch(person -> ((Number)person.get("id")).longValue() == selected)) {
            throw new IllegalArgumentException("Select an active member of this event");
        }
        var granted = access.financialReadPermissions(event, selected);
        var rows = Access.FINANCIAL_READ_PERMISSIONS.stream().sorted().map(key -> {
            String group = key.startsWith("gift.") ? "GIFTS" : "REPORTS";
            return new PermissionRow(key, group, granted.contains(key));
        }).filter(row -> module.equals("ALL") || row.module().equals(module)).toList();
        return Map.of("previewPeople",people, "previewMember",selected, "previewModule",module, "previewRows",rows);
    }

    public record PermissionRow(String key, String module, boolean granted) {}

    public void copy(long event, long actor, long sourceRole, String newName) {
        lock(event, actor);
        var source = db.one("SELECT description FROM event_read_role WHERE event_id=? AND id=? AND active",
                event, sourceRole);
        var grants = new TreeSet<String>();
        for (var row : db.rows("SELECT permission FROM event_read_grant WHERE role_id=?", sourceRole)) {
            grants.add((String) row.get("permission"));
        }
        long copy=save(event, actor, null, newName, (String) source.get("description"), grants);
        weddings.auditTarget(event,actor,"READ_ROLE_COPIED","Source role "+sourceRole,"READ_ROLE",copy);
    }

    private void lock(long event,long actor) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
    }
    public long save(long event,long actor,Long id,String name,String description,Set<String> grants) {
        lock(event,actor);
        name=Rules.text(name,80);
        description=Rules.optional(description,240);
        if(grants.contains("report.export")&&!grants.contains("report.read")) throw new IllegalArgumentException("Grant report viewing before export");
        for(String grant:grants) access.permission(event,actor,grant);
        if(id==null) id=db.insert("INSERT INTO event_read_role(event_id,name,description) VALUES(?,?,?)",event,name,description);
        else if(db.update("UPDATE event_read_role SET name=?,description=? WHERE event_id=? AND id=? AND active",name,description,event,id)!=1)
            throw new IllegalArgumentException("Role unavailable");
        var previous=db.rows("SELECT permission FROM event_read_grant WHERE role_id=? ORDER BY permission",id);
        db.update("DELETE FROM event_read_grant WHERE role_id=?",id);
        for(String key:grants) db.update("INSERT INTO event_read_grant(role_id,permission) VALUES(?,?)",id,key);
        AuditTrail.record(db,event,actor,"ROLE_UPDATED",id+" "+previous+" -> "+new TreeSet<>(grants),"READ_ROLE",id,
                "SUCCESS",java.util.Map.of("permissions",previous.stream().map(row->row.get("permission")).toList()),
                java.util.Map.of("permissions",new TreeSet<>(grants)),null);
        return id;
    }
    public void assign(long event,long actor,long member,Long role) {
        lock(event,actor);
        db.one("SELECT user_id FROM event_member WHERE event_id=? AND user_id=? AND role IN ('VIEWER','FAMILY_MEMBER')",event,member);
        var previous=db.rows("SELECT role_id FROM event_read_assignment WHERE event_id=? AND user_id=?",event,member);
        if(role==null) db.update("DELETE FROM event_read_assignment WHERE event_id=? AND user_id=?",event,member);
        else {
            db.one("SELECT id FROM event_read_role WHERE event_id=? AND id=? AND active",event,role);
            db.update("""
                INSERT INTO event_read_assignment(event_id,user_id,role_id) VALUES(?,?,?)
                ON CONFLICT(event_id,user_id) DO UPDATE SET role_id=excluded.role_id
                """,event,member,role);
        }
        AuditTrail.record(db,event,actor,"READ_ROLE_ASSIGNED","Read role assignment","EVENT_MEMBER",member,"SUCCESS",previous.isEmpty()?null:previous.getFirst(),role==null?null:Map.of("role_id",role),null);
    }
    public void deactivate(long event,long actor,long id) {
        lock(event,actor);
        if(db.update("""
            UPDATE event_read_role SET active=false WHERE event_id=? AND id=? AND active
            AND NOT EXISTS(SELECT 1 FROM event_read_assignment WHERE role_id=?)
            """,event,id,id)!=1) throw new IllegalArgumentException("Remove assignments before deactivating an active role");
        weddings.auditTarget(event,actor,"READ_ROLE_DISABLED",Long.toString(id),"READ_ROLE",id);
    }
}
