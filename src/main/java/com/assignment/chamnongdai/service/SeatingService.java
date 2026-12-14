package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SeatingService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    public SeatingService(Store db,Access access,WeddingService weddings) {
        this.db=db; this.access=access; this.weddings=weddings;
    }
    public record TableForm(Long id,String name,int capacity,String zone,String side,Boolean vip) {
        public TableForm(Long id,String name,int capacity,String zone){this(id,name,capacity,zone,null,null);}
    }
    public record AssignmentForm(long guest,Long tableId,int seats) {}

    private void editable(long event,long actor,String... roles) {
        weddings.state(weddings.lock(event,actor,roles),"DRAFT","PREPARING","READY","ACTIVE");
        PlanEntitlements.event(db,event,"seating");
    }
    public Map<String,Object> directory(long event,long actor,String search,int page) {
        return directory(event,actor,search,page,false);
    }
    public Map<String,Object> directory(long event,long actor,String search,int page,boolean unassigned) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        if(page<1) throw new IllegalArgumentException("Invalid page.");
        return Map.of("tables", db.rows("""
                SELECT t.*,coalesce(sum(a.seats),0) occupied FROM seating_table t
                LEFT JOIN seat_assignment a ON a.event_id=t.event_id AND a.table_id=t.id
                WHERE t.event_id=? GROUP BY t.id ORDER BY t.name,t.id
                """,event), "directory",db.rows("""
                SELECT g.id,g.name,g.invited,coalesce(i.party_count,0) expected, ((i.response='ACCEPTED' AND a.seats<>i.party_count) OR (i.response IN ('DECLINED','CANCELLED') AND a.seats>0) OR (a.seats>g.invited AND a.seats>g.attended)) needs_review,a.table_id,
                       a.seats,t.name table_name FROM guest g
                LEFT JOIN seat_assignment a ON a.event_id=g.event_id AND a.guest_id=g.id
                LEFT JOIN seating_table t ON t.id=a.table_id
                LEFT JOIN personal_invitation i ON i.event_id=g.event_id AND i.guest_id=g.id AND NOT i.revoked
                WHERE g.event_id=? AND NOT g.archived AND (normalize(g.name) ILIKE normalize(?) OR normalize(t.name) ILIKE normalize(?)
                    OR 'G-'||g.id=upper(?) OR 'T-'||t.id=upper(?)) AND (NOT ? OR a.guest_id IS NULL)
                ORDER BY g.name,g.id LIMIT 51 OFFSET ?
                """,event,"%"+search+"%","%"+search+"%",search,search,unassigned,((long)page-1)*50));
    }
    public List<Map<String,Object>> printPlan(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        return db.rows("""
                SELECT t.name,t.zone,t.capacity,t.side,t.vip,
                       t.capacity-coalesce(sum(a.seats) OVER (PARTITION BY t.id),0) remaining,
                       g.name guest_name,gg.name group_name,a.seats
                FROM seating_table t LEFT JOIN seat_assignment a ON a.event_id=t.event_id AND a.table_id=t.id
                LEFT JOIN guest g ON g.id=a.guest_id LEFT JOIN guest_group gg ON gg.id=g.group_id
                WHERE t.event_id=? ORDER BY t.name,t.id,g.name,g.id
                """,event);
    }
    public List<Map<String,Object>> seatingGroups(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        return db.rows("""
                SELECT gg.name,count(*) households,sum(a.seats) seats FROM seat_assignment a
                JOIN guest g ON g.event_id=a.event_id AND g.id=a.guest_id
                LEFT JOIN guest_group gg ON gg.id=g.group_id WHERE a.event_id=? GROUP BY gg.id,gg.name ORDER BY gg.name
                """,event);
    }
    public String export(long event,long actor) {
        weddings.lock(event,actor,"OWNER","MANAGER","RECEPTION");
        var records=printPlan(event,actor);
        var result=new StringBuilder("\uFEFFtable,zone,guest,group,seats,remaining,capacity,side,vip\r\n");
        for(var r:records) result.append(String.join(",",List.of("name","zone","guest_name","group_name","seats","remaining","capacity","side","vip").stream().map(key->GuestTransferService.csv(r.get(key))).toList())).append("\r\n");
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        weddings.audit(event,actor,PlanEntitlements.exportAction(db,event,"seating","SEATING"),ExportAudit.detail("SEATING","CSV",records.size(),Map.of()));return result.toString();
    }
    public byte[] workbook(long event,long actor) throws java.io.IOException {
        weddings.lock(event,actor,"OWNER","MANAGER","RECEPTION");
        var records=printPlan(event,actor);
        var columns=List.of("name","zone","guest_name","group_name","seats","remaining","capacity","side","vip");
        var rows=records.stream().map(r->columns.stream().map(r::get).toList()).toList();
        var totals=seatingGroups(event,actor).stream().map(r->List.of(Objects.toString(r.get("name"),"Unassigned"),r.get("households"),r.get("seats"))).toList();
        var output=new java.io.ByteArrayOutputStream();
        WorkbookExport.write(output,List.of(new WorkbookExport.Sheet("Seating",List.of("Table","Zone","Guest","Group","Seats","Remaining","Capacity","Side","VIP"),rows),
                new WorkbookExport.Sheet("Groups",List.of("Group","Households","Assigned seats"),totals)));
        access.require(event,actor,"OWNER","MANAGER","RECEPTION");
        weddings.audit(event,actor,PlanEntitlements.exportAction(db,event,"seating","SEATING"),ExportAudit.detail("SEATING","XLSX",records.size()+totals.size(),Map.of()));
        return output.toByteArray();
    }
    public void saveTable(long event,long actor,TableForm form) {
        editable(event,actor,"OWNER","MANAGER");
        if(form.capacity()<1 || form.capacity()>1000) throw new IllegalArgumentException("Capacity must be between 1 and 1000.");
        String name=Rules.text(form.name(),80), zone=Rules.optional(form.zone(),80);
        if(form.side()!=null) Rules.choice(form.side(),"BRIDE","GROOM","SHARED");
        Long table=form.id();
        if(table==null) table=db.insert("INSERT INTO seating_table(event_id,name,capacity,zone,side,vip) VALUES(?,?,?,?,coalesce(?,'SHARED'),coalesce(?,false))",event,name,form.capacity(),zone,form.side(),form.vip());
        else {
            if(occupied(event,form.id(),0)>form.capacity()) throw new IllegalArgumentException("Move assigned guests before reducing capacity.");
            requireChange(db.update("UPDATE seating_table SET name=?,capacity=?,zone=?,side=coalesce(?,side),vip=coalesce(?,vip) WHERE event_id=? AND id=?",name,form.capacity(),zone,form.side(),form.vip(),event,form.id()));
        }
        weddings.auditTarget(event,actor,"SEATING_TABLE_SAVED","Table settings saved","SEATING_TABLE",table);
    }
    public void deleteTable(long event,long actor,long tableId) {
        editable(event,actor,"OWNER","MANAGER");
        if(occupied(event,tableId,0)>0) throw new IllegalArgumentException("Move assigned guests before removing the table.");
        requireChange(db.update("DELETE FROM seating_table WHERE event_id=? AND id=?",event,tableId));
        weddings.auditTarget(event,actor,"SEATING_TABLE_REMOVED","Table "+tableId,"SEATING_TABLE",tableId);
    }
    private long occupied(long event,long table,long excludeGuest) {
        return ((Number)db.one("SELECT coalesce(sum(seats),0) used FROM seat_assignment WHERE event_id=? AND table_id=? AND guest_id<>?",event,table,excludeGuest).get("used")).longValue();
    }
    public void assign(long event,long actor,AssignmentForm form) {
        editable(event,actor,"OWNER","MANAGER","RECEPTION");
        db.one("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,form.guest());
        if(form.tableId()==null) db.update("DELETE FROM seat_assignment WHERE event_id=? AND guest_id=?",event,form.guest());
        else {
            int capacity=((Number)db.one("SELECT capacity FROM seating_table WHERE event_id=? AND id=?",event,form.tableId()).get("capacity")).intValue();
            if(form.seats()<1 || occupied(event,form.tableId(),form.guest())+form.seats()>capacity)
                throw new IllegalArgumentException("Choose a positive number of seats within the remaining capacity.");
            db.update("""
                INSERT INTO seat_assignment(event_id,guest_id,table_id,seats) VALUES(?,?,?,?)
                ON CONFLICT(event_id,guest_id) DO UPDATE SET table_id=excluded.table_id,seats=excluded.seats
                """,event,form.guest(),form.tableId(),form.seats());
        }
        weddings.auditTarget(event,actor,"SEAT_ASSIGNMENT_CHANGED","Guest "+form.guest(),"GUEST",form.guest());
    }
    private static void requireChange(int affected) {
        if(affected!=1) throw new IllegalArgumentException("Table not found.");
    }
}
