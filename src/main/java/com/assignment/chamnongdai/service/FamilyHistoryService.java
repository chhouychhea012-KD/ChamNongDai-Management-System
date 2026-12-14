package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class FamilyHistoryService {
    private final WorkspaceService spaces;
    private final Store db;
    public FamilyHistoryService(WorkspaceService spaces,Store db) { this.spaces=spaces; this.db=db; }
    public record Contact(String name,String khmerName,String phone,String relationship,String notes) {}
    public record Entry(long contact,String direction,String occasion,LocalDate date,String currency,String amount,
                        String method,String provenance,String ceremony,String notes) {}

    public record Filter(String q,String direction,String currency,String method,String type,Long person,Integer year,LocalDate start,LocalDate end) {
        public Filter {
            q=q==null?"":q.strip();
            direction=direction==null||direction.isBlank()?"ALL":Rules.choice(direction,"ALL","OUTGOING","HISTORICAL");
            currency=currency==null||currency.isBlank()?"ALL":Rules.choice(currency,"ALL","USD","KHR");
            method=method==null||method.isBlank()?"ALL":Rules.choice(method,"ALL","CASH","BANK","QR","UNKNOWN");
            type=type==null?"":type;
            if(start!=null && end!=null && start.isAfter(end)) throw new IllegalArgumentException("Invalid date range");
        }
    }
    private static final String BOOK="""
        FROM historical_gift h JOIN family_contact c ON c.id=h.contact_id
        LEFT JOIN contact_alias a ON a.alias_id=c.id LEFT JOIN family_contact canonical ON canonical.id=a.canonical_id
        WHERE h.workspace_id=? AND (c.name ILIKE ? OR canonical.name ILIKE ? OR h.occasion ILIKE ?)
        AND (?='ALL' OR h.direction=?) AND (?='ALL' OR h.currency=?) AND (?='ALL' OR h.method=?)
        AND (?='' OR h.ceremony_code=?) AND (cast(? AS bigint) IS NULL OR c.id=? OR canonical.id=?)
        AND (cast(? AS integer) IS NULL OR extract(year FROM h.gift_date)=?)
        AND (cast(? AS date) IS NULL OR h.gift_date>=?) AND (cast(? AS date) IS NULL OR h.gift_date<=?)
        """;
    private Object[] parameters(long id,Filter f) {
        String q="%"+f.q+"%";
        return new Object[]{id,q,q,q,f.direction,f.direction,f.currency,f.currency,f.method,f.method,f.type,f.type,
            f.person,f.person,f.person,f.year,f.year,f.start,f.start,f.end,f.end};
    }

    private Map<String,Object> scope(long id,long actor,boolean write) {
        var workspace=spaces.scope(id,actor,write);
        if(!Boolean.TRUE.equals(workspace.get("history_allowed"))) throw new AccessDeniedException("Private family records");
        if(write) PlanEntitlements.workspace(db,id,"history");
        return workspace;
    }
    public Map<String,Object> directory(long id,long actor,String search,int page) {
        return directory(id,actor,new Filter(search,null,null,null,null,null,null,null,null),page);
    }
    public Map<String,Object> directory(long id,long actor,Filter filter,int page) {
        if(page<1) throw new IllegalArgumentException("Invalid page");
        var workspace=scope(id,actor,false);
        String q="%"+filter.q+"%";
        var contacts=db.rows("SELECT * FROM family_contact WHERE workspace_id=? ORDER BY name,id",id);
        var args=parameters(id,filter);
        var paged=Arrays.copyOf(args,args.length+1);paged[args.length]=(page-1L)*50;
        var entries=db.rows("SELECT h.*,coalesce(canonical.name,c.name) AS name "+BOOK+" ORDER BY h.gift_date DESC,h.id DESC LIMIT 51 OFFSET ?",paged);
        var totals=db.rows("SELECT h.direction,h.currency,sum(h.amount) AS total "+BOOK+
            " AND NOT h.archived GROUP BY h.direction,h.currency ORDER BY h.direction,h.currency",args);
        var linked=db.rows("""
            SELECT coalesce(k.name,c.name) AS name,w.name AS occasion,w.event_date,p.currency,sum(l.amount) AS amount FROM family_guest_link link
            JOIN wedding w ON w.id=link.event_id JOIN family_contact c ON c.id=link.contact_id
            LEFT JOIN contact_alias a ON a.workspace_id=link.workspace_id AND a.alias_id=c.id
            LEFT JOIN family_contact k ON k.id=a.canonical_id
            JOIN effective_gift g ON g.event_id=w.id AND g.guest_id=link.guest_id JOIN payment p ON p.gift_id=g.id
            JOIN ledger_entry l ON l.payment_id=p.id WHERE link.workspace_id=? AND w.status IN ('COMPLETED','ARCHIVED')
              AND (w.owner_id=? OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=?
                    AND (m.role IN ('MANAGER','FINANCE') OR (m.role IN ('VIEWER','FAMILY_MEMBER') AND EXISTS(
                        SELECT 1 FROM event_read_assignment a JOIN event_read_role r ON r.event_id=a.event_id AND r.id=a.role_id AND r.active
                        JOIN event_read_grant g ON g.role_id=r.id AND g.permission='gift.read.all'
                        WHERE a.event_id=m.event_id AND a.user_id=m.user_id)))))
              AND (c.name ILIKE ? OR k.name ILIKE ? OR w.name ILIKE ?) AND (cast(? AS bigint) IS NULL OR c.id=? OR k.id=?)
              AND (?='' OR w.ceremony_code=?) AND (?='ALL' OR p.currency=?) AND (?='ALL' OR p.method=?)
              AND (?<>'OUTGOING') AND (cast(? AS date) IS NULL OR w.event_date>=?) AND (cast(? AS date) IS NULL OR w.event_date<=?)
              AND (cast(? AS integer) IS NULL OR extract(year FROM w.event_date)=?)
              GROUP BY coalesce(k.id,c.id),coalesce(k.name,c.name),w.id,p.currency ORDER BY w.event_date DESC,name
            """,id,actor,actor,q,q,q,filter.person,filter.person,filter.person,filter.type,filter.type,filter.currency,filter.currency,filter.method,filter.method,filter.direction,filter.start,filter.start,filter.end,filter.end,filter.year,filter.year);
        var aliases=db.rows("""
            SELECT a.alias_id,c.name AS alias,k.name AS canonical FROM contact_alias a JOIN family_contact c ON c.id=a.alias_id
            JOIN family_contact k ON k.id=a.canonical_id WHERE a.workspace_id=? ORDER BY c.name
            """,id);
        var model=new HashMap<String,Object>(Map.of("aliases",aliases,"linked",linked,"space",workspace,"contacts",contacts,"entries",entries.stream().limit(50).toList(),
            "totals",totals,"hasNext",entries.size()>50,"page",page,"q",filter.q,"actor",actor));
        model.put("filter",filter);model.put("types",db.rows("SELECT * FROM ceremony_type WHERE active ORDER BY name_en"));
        model.put("contactDirectory",db.rows("""
            SELECT c.*,k.name AS canonical FROM family_contact c LEFT JOIN contact_alias a ON a.alias_id=c.id
            LEFT JOIN family_contact k ON k.id=a.canonical_id WHERE c.workspace_id=?
            AND (cast(? AS bigint) IS NULL OR c.id=? OR k.id=?) AND (c.name ILIKE ? OR c.khmer_name ILIKE ? OR k.name ILIKE ?)
            ORDER BY c.name,c.id
            """,id,filter.person,filter.person,filter.person,q,q,q));
        model.put("aliasHistory",db.rows("SELECT a.*,c.name AS alias,k.name AS canonical FROM contact_alias_history a JOIN family_contact c ON c.id=a.alias_id JOIN family_contact k ON k.id=a.canonical_id WHERE a.workspace_id=? ORDER BY a.id DESC LIMIT 50",id));
        return model;
    }
    public void contact(long id,long actor,Contact c) {
        scope(id,actor,true);
        long key=db.insert("INSERT INTO family_contact(workspace_id,name,khmer_name,phone,relationship,notes) VALUES(?,?,?,?,?,?)",
            id,Rules.text(c.name,160),Rules.optional(c.khmerName,160),Rules.optional(c.phone,40),
            Rules.optional(c.relationship,100),Rules.optional(c.notes,500));
        spaces.audit(id,actor,"CONTACT_ADDED","FAMILY_CONTACT",key);
    }
    public void record(long id,long actor,Entry e) {
        scope(id,actor,true);
        if(e.date==null) throw new IllegalArgumentException("Ceremony date required");
        db.one("SELECT id FROM family_contact WHERE workspace_id=? AND id=?",id,e.contact);
        String ceremony=ceremony(e.ceremony);
        long key=db.insert("""
            INSERT INTO historical_gift(workspace_id,contact_id,direction,occasion,gift_date,currency,amount,method,provenance,recorded_by,ceremony_code,private_note)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
            """,id,e.contact,Rules.choice(e.direction,"HISTORICAL","OUTGOING"),Rules.text(e.occasion,160),e.date,
            e.currency,Rules.money(e.amount,e.currency,true),Rules.choice(e.method,"CASH","BANK","QR","UNKNOWN"),
            Rules.text(e.provenance,240),actor,ceremony,Rules.optional(e.notes,500));
        spaces.audit(id,actor,"HISTORY_RECORDED","FAMILY_HISTORY",key);
    }
    private String ceremony(String type) {
        type=Rules.optional(type,40);
        if(type!=null) db.one("SELECT code FROM ceremony_type WHERE code=? AND active",type);
        return type;
    }
    public void revise(long id,long actor,long key,Entry e,String reason) {
        scope(id,actor,true);
        var before=db.one("SELECT currency,amount FROM historical_gift WHERE workspace_id=? AND id=? AND recorded_by=? AND NOT archived FOR UPDATE",id,key,actor);
        db.one("SELECT id FROM family_contact WHERE workspace_id=? AND id=?",id,e.contact);
        if(e.date==null) throw new IllegalArgumentException("Ceremony date required");
        db.update("INSERT INTO history_revision(gift_id,actor_id,before_value,reason) SELECT id,?,to_jsonb(h),? FROM historical_gift h WHERE id=?",
            actor,Rules.text(reason,400),key);
        db.update("""
            UPDATE historical_gift SET contact_id=?,direction=?,occasion=?,gift_date=?,currency=?,amount=?,method=?,provenance=?,ceremony_code=?,private_note=?
            WHERE id=?
            """,e.contact,Rules.choice(e.direction,"OUTGOING","HISTORICAL"),Rules.text(e.occasion,160),e.date,e.currency,Rules.money(e.amount,e.currency,true),
            Rules.choice(e.method,"CASH","BANK","QR","UNKNOWN"),Rules.text(e.provenance,240),ceremony(e.ceremony),Rules.optional(e.notes,500),key);
        AuditTrail.workspace(db,id,actor,"HISTORY_REVISED","FAMILY_HISTORY",key,"SUCCESS",null,before,db.one("SELECT currency,amount FROM historical_gift WHERE id=?",key),reason);
    }
    public List<Map<String,Object>> versions(long id,long actor,long key) {
        scope(id,actor,false);
        db.one("SELECT id FROM historical_gift WHERE workspace_id=? AND id=?",id,key);
        return db.rows("""
            SELECT r.reason,r.before_value->>'occasion' AS occasion,r.before_value->>'gift_date' AS day,
                r.before_value->>'amount' AS amount,r.before_value->>'currency' AS currency,u.display_name
            FROM history_revision r JOIN app_user u ON u.id=r.actor_id WHERE r.gift_id=? ORDER BY r.id DESC
            """,key);
    }
    public void link(long id,long actor,long contact,long event,long guest) {
        scope(id,actor,true);
        db.one("""
            SELECT g.id FROM guest g JOIN wedding w ON w.id=g.event_id JOIN family_contact c ON c.workspace_id=w.workspace_id
            WHERE w.workspace_id=? AND c.id=? AND w.id=? AND g.id=? AND (w.owner_id=? OR EXISTS(
            SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=? AND m.role IN ('MANAGER','FINANCE')))
            """,id,contact,event,guest,actor,actor);
        db.update("""
            INSERT INTO family_guest_link(workspace_id,contact_id,event_id,guest_id,linked_by) VALUES(?,?,?,?,?)
            ON CONFLICT(event_id,guest_id) DO UPDATE SET contact_id=excluded.contact_id,linked_by=excluded.linked_by,linked_at=now()
            """,id,contact,event,guest,actor);
        spaces.audit(id,actor,"GUEST_CONTACT_LINKED","GUEST",guest);
    }
    public void alias(long id,long actor,long alias,Long canonical,String reason) {
        scope(id,actor,true);
        reason=Rules.text(reason,240);
        db.one("SELECT id FROM family_contact WHERE workspace_id=? AND id=?",id,alias);
        boolean split=canonical==null;
        if(split) {
            canonical=((Number)db.one("SELECT canonical_id FROM contact_alias WHERE workspace_id=? AND alias_id=?",id,alias).get("canonical_id")).longValue();
            if(db.update("DELETE FROM contact_alias WHERE workspace_id=? AND alias_id=?",id,alias)!=1)
                throw new IllegalArgumentException("No contact link to remove");
        } else {
            db.one("SELECT id FROM family_contact WHERE workspace_id=? AND id=?",id,canonical);
            if(alias==canonical || db.exists("SELECT 1 FROM contact_alias WHERE alias_id IN (?,?) OR canonical_id=?",alias,canonical,alias))
                throw new IllegalArgumentException("Separate existing contact links before combining these contacts");
            db.update("INSERT INTO contact_alias(workspace_id,alias_id,canonical_id,linked_by,reason) VALUES(?,?,?,?,?)",
                id,alias,canonical,actor,reason);
        }
        db.insert("INSERT INTO contact_alias_history(workspace_id,alias_id,canonical_id,action,reason,actor_id) VALUES(?,?,?,?,?,?)",id,alias,canonical,split?"SPLIT":"MERGE",reason,actor);
        spaces.audit(id,actor,split?"CONTACT_SPLIT":"CONTACT_MERGED","FAMILY_CONTACT",alias);
    }
    public void reminder(long id,long actor,long contact,String occasion,LocalDate day) {
        scope(id,actor,true);
        if(day==null || day.isBefore(LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh")))) throw new IllegalArgumentException("Choose today or a future date");
        db.one("SELECT id FROM family_contact WHERE workspace_id=? AND id=?",id,contact);
        long key=db.insert("INSERT INTO family_reminder(workspace_id,contact_id,owner_id,occasion,remind_on) VALUES(?,?,?,?,?)",
            id,contact,actor,Rules.text(occasion,160),day);
        spaces.audit(id,actor,"REMINDER_CREATED","FAMILY_REMINDER",key);
    }
    public int importBook(long id,long actor,byte[] data) {
        scope(id,actor,true);
        if(data.length==0 || data.length>250000) throw new IllegalArgumentException("Choose a file up to 250 KB");
        String digest=IdentityService.digest(Base64.getEncoder().encodeToString(data));
        var existing=db.rows("SELECT rows_imported FROM family_import WHERE workspace_id=? AND digest=?",id,digest);
        if(!existing.isEmpty()) return ((Number)existing.getFirst().get("rows_imported")).intValue();
        List<List<String>> rows;
        if(data.length>2 && data[0]=='P' && data[1]=='K') rows=GuestWorkbook.read(data);
        else {
            try {
                var csv=java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data)).toString();
                rows=GuestTransferService.parse(csv.startsWith("\uFEFF")?csv.substring(1):csv);
            } catch(java.nio.charset.CharacterCodingException ex){throw new IllegalArgumentException("Use a UTF-8 CSV or a single-sheet XLSX");}
        }
        var header=List.of("contact","direction","occasion","date","currency","amount","method","source");
        if(rows.size()<2 || rows.size()>501 || !rows.getFirst().equals(header)) throw new IllegalArgumentException("Use the eight required columns and 1 to 500 data rows");
        for(int i=1;i<rows.size();i++){
            var r=rows.get(i);
            if(r.size()!=8) throw new IllegalArgumentException("Invalid column count at row "+(i+1));
            try {
                record(id,actor,new Entry(Long.parseLong(r.get(0)),r.get(1),r.get(2),LocalDate.parse(r.get(3)),
                    r.get(4),r.get(5),r.get(6),r.get(7),null,null));
            } catch(RuntimeException ex) {throw new IllegalArgumentException("Invalid family history entry at row "+(i+1),ex);}
        }
        int count=rows.size()-1;
        long key=db.insert("INSERT INTO family_import(workspace_id,digest,actor_id,rows_imported) VALUES(?,?,?,?)",id,digest,actor,count);
        spaces.audit(id,actor,"FAMILY_BOOK_IMPORTED","FAMILY_BOOK_IMPORT",key);
        return count;
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] workbook(long id,long actor,Filter filter) throws java.io.IOException {
        var rows=export(id,actor,filter);
        byte[] bytes=WorkbookExport.bytes(List.of(new WorkbookExport.Sheet("Family History",
                List.of("Contact","Direction","Occasion","Date","Currency","Amount","Method","Source"),rows)));
        scope(id,actor,false);
        return bytes;
    }
    public List<List<Object>> export(long id,long actor,Filter filter) {
        scope(id,actor,false);
        var rows=db.rows("SELECT h.*,coalesce(canonical.name,c.name) AS name "+BOOK+" AND NOT h.archived ORDER BY h.gift_date,h.id",parameters(id,filter));
        spaces.auditExport(id,actor,"FAMILY_HISTORY_EXPORTED",id,ExportAudit.detail("FAMILY_HISTORY","XLSX",rows.size(),filter));
        return rows.stream().map(r->List.of(r.get("name"),r.get("direction"),r.get("occasion"),r.get("gift_date").toString(),
            r.get("currency"),r.get("amount"),r.get("method"),r.get("provenance"))).toList();
    }
    public void correct(long id,long actor,long entry,String amount,String reason) {
        scope(id,actor,true);
        var row=db.one("SELECT currency,amount FROM historical_gift WHERE workspace_id=? AND id=? AND recorded_by=? AND NOT archived FOR UPDATE",id,entry,actor);
        var value=Rules.money(amount,(String)row.get("currency"),true);
        db.update("INSERT INTO history_revision(gift_id,actor_id,before_value,reason) SELECT id,?,to_jsonb(h),? FROM historical_gift h WHERE id=?",
            actor,Rules.text(reason,400),entry);
        db.update("UPDATE historical_gift SET amount=? WHERE id=?",value,entry);
        AuditTrail.workspace(db,id,actor,"HISTORY_AMOUNT_CORRECTED","FAMILY_HISTORY",entry,"SUCCESS",null,row,Map.of("currency",row.get("currency"),"amount",value),reason);
    }
    public void archive(long id,long actor,long entry,String reason) {
        scope(id,actor,true);
        reason=Rules.text(reason,400);
        int saved=db.update("""
            INSERT INTO history_revision(gift_id,actor_id,before_value,reason)
            SELECT id,?,to_jsonb(h),? FROM historical_gift h WHERE workspace_id=? AND id=? AND recorded_by=? AND NOT archived
            """,actor,reason,id,entry,actor);
        if(saved!=1) throw new IllegalArgumentException("No editable record");
        if(db.update("UPDATE historical_gift SET archived=true,archive_reason=? WHERE workspace_id=? AND id=? AND recorded_by=? AND NOT archived",
            reason,id,entry,actor)!=1) throw new IllegalArgumentException("No editable record");
        AuditTrail.workspace(db,id,actor,"HISTORY_ARCHIVED","FAMILY_HISTORY",entry,"SUCCESS",null,Map.of("archived",false),Map.of("archived",true),reason);
    }
}
