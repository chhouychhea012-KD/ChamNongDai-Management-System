package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.text.Normalizer;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GuestTransferService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    static final int MAX_BYTES=250_000;
    public GuestTransferService(Store db, WeddingService weddings, Access access) {
        this.db=db; this.weddings=weddings; this.access=access;
    }
    private void editable(long event,long actor) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
    }
    public long preview(long event,long actor,byte[] bytes) {
        editable(event,actor);
        if(bytes.length==0 || bytes.length>MAX_BYTES) throw new IllegalArgumentException("Choose a UTF-8 CSV up to 250 KB.");
        List<List<String>> rows;
        if(bytes.length>=4 && bytes[0]=='P' && bytes[1]=='K' && bytes[2]==3 && bytes[3]==4) rows=GuestWorkbook.read(bytes);
        else {
            String source;
            try {source=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();}
            catch(CharacterCodingException ex){throw new IllegalArgumentException("Choose a UTF-8 CSV or XLSX workbook.");}
            if(source.indexOf('\0')>=0) throw new IllegalArgumentException("Choose a text CSV or XLSX workbook.");
            rows=parse(source.replaceFirst("^\uFEFF",""));
        }
        if(rows.size()<2 || rows.size()>501) throw new IllegalArgumentException("Include a header and between 1 and 500 guests.");
        var headers=rows.getFirst().stream().map(v->v.strip().toLowerCase(Locale.ROOT)).toList();
        if(!headers.containsAll(List.of("name","side")) || new HashSet<>(headers).size()!=headers.size())
            throw new IllegalArgumentException("CSV headers must include name and side. Each header may appear once.");
        long job=db.insert("INSERT INTO guest_import(event_id,actor_id) VALUES(?,?)",event,actor);
        Set<String> names=new HashSet<>(),phones=new HashSet<>();
        for(int row=1;row<rows.size();row++) {
            var cells=rows.get(row);
            String issue=null,name=null,phone=null,side=null;
            Integer invited=null;
            Long groupId=null;
            try {
                if(cells.size()!=headers.size()) throw new IllegalArgumentException("Column count differs from the header.");
                name=Rules.text(Normalizer.normalize(value(cells,headers,"name"),Normalizer.Form.NFC),160);
                side=Rules.choice(value(cells,headers,"side").toUpperCase(Locale.ROOT),"BRIDE","GROOM","SHARED");
                phone=Rules.optional(value(cells,headers,"phone"),40);
                String group=value(cells,headers,"group");
                if(!group.isEmpty()) {
                    var match=db.rows("SELECT id FROM guest_group WHERE event_id=? AND lower(name)=lower(?) AND NOT archived",event,group);
                    if(match.size()!=1) throw new IllegalArgumentException("Group must match one active event group.");
                    groupId=((Number)match.getFirst().get("id")).longValue();
                }
                String count=value(cells,headers,"invited");
                try { invited=Rules.count(count.isBlank()?1:Integer.parseInt(count)); }
                catch(NumberFormatException ex){throw new IllegalArgumentException("Invited count must be a whole number.");}
                boolean newName=names.add(name.toLowerCase(Locale.ROOT));
                String normalizedPhone=phone==null?"":phone.replaceAll("[^0-9]","");
                boolean newPhone=normalizedPhone.isEmpty() || phones.add(normalizedPhone);
                if(!newName || !newPhone || db.exists("SELECT id FROM guest WHERE event_id=? AND (lower(name)=lower(?) OR (regexp_replace(phone,'[^0-9]','','g')=nullif(?,'')))",event,name,normalizedPhone))
                    throw new IllegalArgumentException("Possible duplicate guest name or phone.");
            } catch(IllegalArgumentException invalid) { issue=invalid.getMessage(); }
            db.update("INSERT INTO guest_import_row(job_id,line,name,phone,side,invited,issue,group_id) VALUES(?,?,?,?,?,?,?,?)",
                    job,row+1,name,phone,side,invited,issue,groupId);
        }
        db.update("UPDATE guest_import SET row_count=?,error_count=(SELECT count(issue) FROM guest_import_row WHERE job_id=?) WHERE id=?",rows.size()-1,job,job);
        weddings.auditTarget(event,actor,"GUEST_IMPORT_PREVIEW","Job "+job,"GUEST_IMPORT",job);
        return job;
    }
    private static String value(List<String> cells,List<String> headers,String name) {
        int i=headers.indexOf(name);
        return i<0?"":cells.get(i).strip();
    }
    static List<List<String>> parse(String source) {
        List<List<String>> result=new ArrayList<>();
        List<String> cells=new ArrayList<>();
        StringBuilder cell=new StringBuilder();
        boolean quoted=false,closed=false;
        for(int i=0;i<source.length();i++) {
            char ch=source.charAt(i);
            if(quoted) {
                if(ch=='"') {
                    if(i+1<source.length() && source.charAt(i+1)=='"') {cell.append('"');i++;}
                    else {quoted=false;closed=true;}
                } else cell.append(ch);
            } else if(ch==',' || ch=='\n' || ch=='\r') {
                cells.add(cell.toString()); cell.setLength(0); closed=false;
                if(cells.size()>40) throw new IllegalArgumentException("Too many columns.");
                if(ch!=',') {
                    if(ch=='\r' && i+1<source.length() && source.charAt(i+1)=='\n') i++;
                    result.add(cells); cells=new ArrayList<>();
                    if(result.size()>501) throw new IllegalArgumentException("Maximum 500 guests per upload.");
                }
            } else if(ch=='"' && cell.isEmpty() && !closed) quoted=true;
            else if(ch=='"' || closed) throw new IllegalArgumentException("Invalid CSV quotation.");
            else cell.append(ch);
        }
        if(quoted) throw new IllegalArgumentException("A quoted field is incomplete.");
        if(!cells.isEmpty() || !cell.isEmpty() || closed) {cells.add(cell.toString());result.add(cells);}
        return result;
    }
    @org.springframework.scheduling.annotation.Scheduled(fixedDelayString="${app.import-cleanup-ms:3600000}")
    public void cleanupStaging() {
        db.update("UPDATE invitation_delivery SET status='UNKNOWN',updated_at=now() WHERE status='ATTEMPTING' AND created_at<now()-interval '1 hour'");
        db.update("DELETE FROM guest_import_row r USING guest_import j WHERE j.id=r.job_id AND j.created_at<now()-interval '30 days'");
    }
    public Map<String,Object> inspect(long event,long actor,long job) {
        access.require(event,actor,"OWNER","MANAGER");
        return Map.of("job",db.one("SELECT * FROM guest_import WHERE id=? AND event_id=? AND actor_id=?",job,event,actor),
                "rows",db.rows("SELECT * FROM guest_import_row WHERE job_id=? ORDER BY line",job));
    }
    public List<Map<String,Object>> history(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER");
        return db.rows("""
            SELECT j.id,j.created_at,j.created_count,j.row_count,j.error_count,u.display_name,
              CASE WHEN j.created_count IS NOT NULL THEN 'COMMITTED' WHEN j.created_at<now()-interval '30 minutes' THEN 'EXPIRED'
                   WHEN j.error_count>0 THEN 'INVALID' ELSE 'PREVIEW' END AS status
            FROM guest_import j JOIN app_user u ON u.id=j.actor_id WHERE j.event_id=? AND j.actor_id=? ORDER BY j.id DESC LIMIT 30
            """,event,actor);
    }
    public int commit(long event,long actor,long job) {
        editable(event,actor);
        var record=db.one("SELECT created_count,(created_at>now()-interval '30 minutes') fresh FROM guest_import WHERE id=? AND event_id=? AND actor_id=? FOR UPDATE",job,event,actor);
        if(record.get("created_count")!=null) return ((Number)record.get("created_count")).intValue();
        if(!Boolean.TRUE.equals(record.get("fresh"))) throw new IllegalArgumentException("Preview expired. Upload again.");
        var rows=db.rows("SELECT * FROM guest_import_row WHERE job_id=? ORDER BY line",job);
        if(rows.stream().anyMatch(r->r.get("issue")!=null)) throw new IllegalArgumentException("Fix all marked rows and upload again.");
        for(var row:rows) weddings.guest(event,actor,null,(String)row.get("name"),(String)row.get("phone"),(String)row.get("side"),(Long)row.get("group_id"),((Number)row.get("invited")).intValue(),false);
        db.update("UPDATE guest_import SET committed_at=now(),created_count=? WHERE id=?",rows.size(),job);
        weddings.auditTarget(event,actor,"GUEST_IMPORT_COMMITTED","Job "+job+" / "+rows.size()+" guests","GUEST_IMPORT",job);
        return rows.size();
    }
    public String csvTemplate(long event,long actor){
        access.require(event,actor,"OWNER","MANAGER");
        weddings.audit(event,actor,"GUEST_TEMPLATE_DOWNLOADED",ExportAudit.detail("GUEST_IMPORT_TEMPLATE","CSV",0,Map.of()));
        return "\uFEFFname,phone,side,invited,group\r\n";
    }
    public String errorReport(long event,long actor,long job){
        access.require(event,actor,"OWNER","MANAGER");
        db.one("SELECT id FROM guest_import WHERE id=? AND event_id=? AND actor_id=?",job,event,actor);
        var issues=db.rows("SELECT line,name,issue FROM guest_import_row WHERE job_id=? AND issue IS NOT NULL ORDER BY line",job);
        var out=new StringBuilder("\uFEFFrow,name,issue\r\n");
        for(var row:issues)out.append(row.get("line")).append(',').append(csv(row.get("name"))).append(',').append(csv(row.get("issue"))).append("\r\n");
        access.require(event,actor,"OWNER","MANAGER");
        weddings.audit(event,actor,"IMPORT_ERRORS_DOWNLOADED",ExportAudit.detail("GUEST_IMPORT_ERRORS","CSV",issues.size(),Map.of("job",job)));
        return out.toString();
    }
    public String export(long event,long actor,GuestSearch search) {
        StringBuilder out=new StringBuilder("\uFEFFname,phone,side,invited,group\r\n");
        var guests=exportRows(event,actor,search);
        for(var g:guests) out.append(csv(g.get("name"))).append(',').append(csv(g.get("phone"))).append(',').append(csv(g.get("side"))).append(',').append(g.get("invited")).append(',').append(csv(g.get("group_name"))).append("\r\n");
        access.require(event,actor,"OWNER","MANAGER");
        weddings.audit(event,actor,"GUEST_DIRECTORY_EXPORTED",ExportAudit.detail("GUEST_DIRECTORY","CSV",guests.size(),search));
        return out.toString();
    }
    private List<Map<String,Object>> exportRows(long event,long actor,GuestSearch search) {
        weddings.lock(event,actor,"OWNER","MANAGER");
        return search.records(db,event,true,null,0);
    }
    public byte[] workbook(long event,long actor,GuestSearch search,boolean template) throws java.io.IOException {
        access.require(event,actor,"OWNER","MANAGER");
        List<List<Object>> rows=template ? List.of() : exportRows(event,actor,search).stream()
                .map(g->List.of(g.get("name"),Objects.toString(g.get("phone"),""),g.get("side"),g.get("invited"),Objects.toString(g.get("group_name"),""))).toList();
        var bytes=new java.io.ByteArrayOutputStream();
        WorkbookExport.write(bytes,List.of(new WorkbookExport.Sheet("Guests",List.of("name","phone","side","invited","group"),rows)));
        access.require(event,actor,"OWNER","MANAGER");
        if(template) weddings.audit(event,actor,"GUEST_TEMPLATE_DOWNLOADED",ExportAudit.detail("GUEST_IMPORT_TEMPLATE","XLSX",0,Map.of()));
        else weddings.audit(event,actor,"GUEST_DIRECTORY_EXPORTED",ExportAudit.detail("GUEST_DIRECTORY","XLSX",rows.size(),search));
        return bytes.toByteArray();
    }
    public static String csv(Object raw) {
        String value=Objects.toString(raw,"");
        String trimmed=value.stripLeading();
        if(!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0))>=0 || (!value.isEmpty() && Character.isISOControl(value.charAt(0)))) value="'"+value;
        return "\""+value.replace("\"","\"\"")+"\"";
    }
}
