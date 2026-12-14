package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformService {
    private final Store db;
    public PlatformService(Store db) { this.db = db; }

    public void authorize(long actor, boolean superOnly) {
        if (!db.exists("SELECT id FROM app_user WHERE id=? AND enabled AND (role='SUPER_ADMIN' OR (role='ADMIN' AND NOT ?))", actor, superOnly))
            throw new AccessDeniedException("Administration denied");
    }
    public static final List<String> DELEGABLE=List.of("account.profile","directory.contact","directory.export","audit.read","audit.export");
    public boolean permitted(long actor,String key) {
        return DELEGABLE.contains(key) && db.exists("""
            SELECT u.id FROM app_user u WHERE u.id=? AND u.enabled AND (u.role='SUPER_ADMIN' OR
             (u.role='ADMIN' AND coalesce((SELECT granted FROM admin_grant_change WHERE user_id=u.id AND permission=? ORDER BY id DESC LIMIT 1),false)))
            """,actor,key);
    }
    public void require(long actor,String key) {
        if(!permitted(actor,key))throw new AccessDeniedException("Administration denied");
    }
    @Transactional
    public void delegate(long actor,long target,String key,boolean granted,String reason) {
        authorize(actor,true);
        if(actor==target || !DELEGABLE.contains(key) || !db.exists("SELECT id FROM app_user WHERE id=? AND role='ADMIN' AND enabled FOR UPDATE",target))
            throw new AccessDeniedException("Protected account");
        reason=Rules.text(reason,240);
        if(permitted(target,key)==granted)return;
        db.insert("INSERT INTO admin_grant_change(actor_id,user_id,permission,granted,reason) VALUES(?,?,?,?,?)",actor,target,key,granted,reason);
        AuditTrail.record(db,null,actor,granted?"ADMIN_GRANT_ADDED":"ADMIN_GRANT_REVOKED",Long.toString(target),"ACCOUNT",target,"SUCCESS",
                Map.of("permissions",key,"enabled",!granted),Map.of("permissions",key,"enabled",granted),reason);
    }
    private void audit(long actor, String action, long id) {
        String target=switch(action){
            case "PLAN_DRAFT_UPDATED","PLAN_DRAFT","PLAN_RETIRED","PLAN_PUBLISHED" -> "PLAN_VERSION";
            case "CONTENT_DRAFT","CONTENT_PUBLISHED" -> "SITE_CONTENT";
            case "SUPPORT_UPDATED" -> "SUPPORT_TICKET";
            case "MAINTENANCE_SCHEDULED","MAINTENANCE_CANCELLED" -> "MAINTENANCE_WINDOW";
            case "PLATFORM_SETTING_CHANGED" -> "PLATFORM_SETTING";
            default -> null;
        };
        AuditTrail.target(db,null,actor,action,Long.toString(id),target,id);
    }
    private void audit(long actor,String action,String detail){
        if(action.endsWith("_EXPORTED")){AuditTrail.target(db,null,actor,action,detail,"PLATFORM_REPORT",action);return;}
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES (?,?,?,?)", actor, action, detail,com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    public static String email(String value) {
        String address = Rules.text(value,254).toLowerCase(Locale.ROOT);
        if (!address.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new IllegalArgumentException("Valid email required");
        return address;
    }
    public Map<String,Object> published(String page, String locale) {
        var results = db.rows("""
            SELECT id,title,body,published_at,locale FROM site_content WHERE page=? AND locale IN (?,'en')
              AND published_at IS NOT NULL ORDER BY (locale=?) DESC,published_at DESC,id DESC LIMIT 1
            """, page,locale,locale);
        return results.isEmpty() ? null : results.getFirst();
    }
    public List<Map<String,Object>> documents(long actor) {
        authorize(actor,false);
        return db.rows("SELECT * FROM site_content ORDER BY id DESC LIMIT 100");
    }
    @Transactional
    public long draft(long actor,String page,String language,String title,String body) {
        Rules.choice(page,"terms","privacy-policy","about","help","notice");
        Rules.choice(language,"en","km");
        authorize(actor,false);
        long id = db.insert("INSERT INTO site_content(page,locale,title,body,author_id) VALUES(?,?,?,?,?)",
            page,language,Rules.text(title,180),Rules.text(body,20_000),actor);
        audit(actor,"CONTENT_DRAFT",id);
        return id;
    }
    @Transactional
    public void publish(long actor,long id) {
        var document = db.one("SELECT page FROM site_content WHERE id=? FOR UPDATE",id);
        boolean privileged = List.of("terms","privacy-policy","notice").contains(document.get("page"));
        authorize(actor,privileged);
        if (db.update("UPDATE site_content SET published_by=?,published_at=clock_timestamp() WHERE id=? AND published_at IS NULL",actor,id)==1)
            audit(actor,"CONTENT_PUBLISHED",id);
    }
    @Transactional
    public void contact(String name,String email,String subject,String body) {
        db.insert("INSERT INTO support_ticket(name,email,subject,message) VALUES(?,?,?,?)",
            Rules.text(name,120),email(email),Rules.text(subject,160),Rules.text(body,3000));
    }
    public List<Map<String,Object>> tickets(long actor,String status,int page) {
        authorize(actor,false);
        Rules.choice(status,"","OPEN","IN_PROGRESS","RESOLVED");
        return db.rows("""
            SELECT t.id,t.subject,t.status,t.created_at,u.display_name FROM support_ticket t
              LEFT JOIN app_user u ON u.id=t.assigned_to WHERE (?='' OR t.status=?) ORDER BY t.id DESC LIMIT 26 OFFSET ?
            """,status,status,offset(page));
    }
    public Map<String,Object> ticket(long actor,long id) {
        authorize(actor,false);
        return db.one("SELECT t.*,u.display_name FROM support_ticket t LEFT JOIN app_user u ON u.id=t.assigned_to WHERE t.id=?",id);
    }
    public List<Map<String,Object>> notes(long actor,long id) {
        authorize(actor,false);
        return db.rows("SELECT n.created_at,n.body,u.display_name FROM support_note n JOIN app_user u ON u.id=n.actor_id WHERE ticket_id=? ORDER BY n.id",id);
    }
    @Transactional
    public void triage(long actor,long id,String status,String note,boolean assign) {
        triage(actor,id,status,note,assign?actor:null);
    }
    @Transactional
    public void triage(long actor,long id,String status,String note,Long assigned) {
        authorize(actor,false);
        Rules.choice(status,"OPEN","IN_PROGRESS","RESOLVED");
        note = Rules.optional(note,1200);
        if(assigned!=null && !db.exists("SELECT id FROM app_user WHERE id=? AND enabled AND role IN ('ADMIN','SUPER_ADMIN') FOR SHARE",assigned))
            throw new IllegalArgumentException("Choose an enabled support administrator.");
        if (db.update("UPDATE support_ticket SET status=?,assigned_to=coalesce(?,assigned_to) WHERE id=?",status,assigned,id)!=1)
            throw new IllegalArgumentException("Request not found");
        if (note!=null) db.insert("INSERT INTO support_note(ticket_id,actor_id,body) VALUES(?,?,?)",id,actor,note);
        audit(actor,"SUPPORT_UPDATED",id);
    }

    public static long offset(int page) { return 25L * Math.max(0,page-1L); }
    public List<Map<String,Object>> directory(long actor,String search,String role,String status,int page) {
        return directory(actor,search,role,status,page,"newest");
    }
    public List<Map<String,Object>> directory(long actor,String search,String role,String status,int page,String sort) {
        authorize(actor,false);
        return directoryRows(search,role,status,sort,26,offset(page));
    }
    private List<Map<String,Object>> directoryRows(String search,String role,String status,String sort,Integer limit,long offset){
        String order=switch(sort) {
            case "newest" -> "id DESC";
            case "oldest" -> "id";
            case "name" -> "lower(display_name),id";
            case "email" -> "email,id";
            default -> throw new IllegalArgumentException("Unknown directory sort.");
        };
        role = Rules.choice(role,"","ADMIN","CLIENT","SUPER_ADMIN");
        status = Rules.choice(status,"","enabled","disabled","ACTIVE","SUSPENDED","DEACTIVATED","PENDING");
        String q = search.strip().toLowerCase(Locale.ROOT);
        return db.rows("""
            SELECT id,display_name,email,role,enabled,verified_at,created_at,lifecycle FROM app_user
            WHERE (strpos(lower(display_name),?)>0 OR strpos(email,?)>0) AND (?='' OR role=?)
              AND (?='' OR (? IN ('enabled','disabled') AND enabled=(?='enabled')) OR lifecycle=?) ORDER BY
            """+order+" LIMIT ? OFFSET ?",q,q,role,role,status,status,status,status,limit,offset);
    }
    public List<Map<String,Object>> publicPlans() {
        return db.rows("SELECT * FROM plan_version WHERE published_at IS NOT NULL AND retired_at IS NULL ORDER BY price,code");
    }
    @Transactional
    public void status(long actor,long target,boolean enabled,String reason) {
        authorize(actor,false);
        var row=db.one("SELECT role,lifecycle,enabled FROM app_user WHERE id=? FOR UPDATE",target);
        if(target==actor || "SUPER_ADMIN".equals(row.get("role"))) throw new AccessDeniedException("Protected account");
        if(!"CLIENT".equals(row.get("role"))) authorize(actor,true);
        if(!enabled && db.exists("SELECT id FROM cashier_shift WHERE user_id=? AND status<>'CLOSED'",target))
            throw new IllegalArgumentException("Close active shifts before disabling this account");
        if("DEACTIVATED".equals(row.get("lifecycle")) || "PENDING".equals(row.get("lifecycle")))
            throw new IllegalArgumentException("Account cannot change status through this action.");
        reason=Rules.text(reason,240);
        if(row.get("enabled").equals(enabled)) return;
        db.update("UPDATE app_user SET enabled=?,lifecycle=? WHERE id=?",enabled,enabled?"ACTIVE":"SUSPENDED",target);
        if(!enabled) {
            db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",target);
            db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL",target);
        }
        AuditTrail.record(db,null,actor,"ACCOUNT_STATUS",target+" / "+(enabled?"ENABLED":"SUSPENDED")+" / "+reason,
                "ACCOUNT",target,"SUCCESS",Map.of("enabled",row.get("enabled"),"lifecycle",row.get("lifecycle")),
                Map.of("enabled",enabled,"lifecycle",enabled?"ACTIVE":"SUSPENDED"),reason);
    }
    public List<Map<String,Object>> bulkTargets(long actor,List<Long> ids) {
        authorize(actor,false);
        if(ids.isEmpty() || ids.size()>100) throw new IllegalArgumentException("Select between 1 and 100 clients.");
        return ids.stream().distinct().sorted().map(id->{
            var row=db.one("SELECT id,display_name,email,role,enabled,lifecycle FROM app_user WHERE id=?",id);
            if(!"CLIENT".equals(row.get("role")) || id==actor) throw new AccessDeniedException("Client accounts only.");
            if(!List.of("ACTIVE","SUSPENDED").contains(row.get("lifecycle"))) throw new IllegalArgumentException("Ineligible account.");
            return row;
        }).toList();
    }
    @Transactional
    public void bulk(long actor,List<Long> ids,boolean enabled,String reason) {
        for(var row:bulkTargets(actor,ids)) status(actor,((Number)row.get("id")).longValue(),enabled,reason);
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] userFile(long actor,ExportAudit.Users filter,String format) throws java.io.IOException {
        Rules.choice(format,"xlsx","csv");
        var rows=exportUsers(actor,filter,format);
        byte[] result=renderExport(format,List.of("id","display_name","email","role","lifecycle","created_at"),rows,"Accounts");
        require(actor,"directory.export");
        return result;
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] auditFile(long actor,String q,String format) throws java.io.IOException {
        return auditFile(actor,q,format,AuditFilter.ALL);
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] auditFile(long actor,String q,String format,AuditFilter filter) throws java.io.IOException {
        Rules.choice(format,"xlsx","csv");
        var rows=exportAudit(actor,q,format,filter);
        byte[] result=renderExport(format,List.of("id","created_at","actor","action"),rows,"Audit");
        require(actor,"audit.export");
        return result;
    }
    private static byte[] renderExport(String format,List<String> columns,List<Map<String,Object>> rows,String sheet) throws java.io.IOException {
        var records=rows.stream().map(row->columns.stream().map(key->row.get(key).toString()).toList()).toList();
        if(format.equals("xlsx"))return WorkbookExport.bytes(List.of(new WorkbookExport.Sheet(sheet,columns,records)));
        var csv=new StringBuilder("\uFEFF").append(String.join(",",columns)).append("\r\n");
        records.forEach(row->csv.append(row.stream().map(GuestTransferService::csv).collect(java.util.stream.Collectors.joining(","))).append("\r\n"));
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    @Transactional
    public List<Map<String,Object>> exportUsers(long actor) {
        return exportUsers(actor,new ExportAudit.Users("","","","newest"),"CSV");
    }
    public List<Map<String,Object>> exportUsers(long actor,ExportAudit.Users filter,String format){
        require(actor,"directory.export");
        var rows=directoryRows(filter.q(),filter.role(),filter.status(),filter.sort(),null,0);
        audit(actor,"USER_DIRECTORY_EXPORTED",ExportAudit.detail("PLATFORM_USERS",format,rows.size(),filter));
        return rows;
    }
    private static final String AUDIT_FILTER="""
        FROM audit_log a LEFT JOIN app_user u ON u.id=a.actor_id WHERE a.event_id IS NULL
        AND (strpos(lower(a.action),lower(?))>0 OR strpos(lower(coalesce(u.display_name,'')),lower(?))>0)
        """;
    public long auditCount(long actor,String query) {
        return auditCount(actor,query,AuditFilter.ALL);
    }
    public long auditCutoff(long actor) {
        require(actor,"audit.read");
        return ((Number)db.one("SELECT coalesce(max(id),0) AS high FROM audit_log WHERE event_id IS NULL").get("high")).longValue();
    }
    public long auditCount(long actor,String query,AuditFilter filter) {
        require(actor,"audit.read");
        var args=new java.util.ArrayList<Object>(List.of(query,query));
        var sql=platformAuditQuery("SELECT count(*) AS total ",filter,args);
        return ((Number)db.one(sql.toString(),args.toArray()).get("total")).longValue();
    }
    public List<Map<String,Object>> auditTrail(long actor,String query,int page) {
        return auditTrail(actor,query,page,AuditFilter.ALL);
    }
    public List<Map<String,Object>> auditTrail(long actor,String query,int page,AuditFilter filter) {
        require(actor,"audit.read");
        var args=new java.util.ArrayList<Object>(List.of(actor,query,query));
        var sql=platformAuditQuery("""
            SELECT a.id,a.created_at,a.action,CASE WHEN EXISTS(SELECT 1 FROM app_user WHERE id=? AND role='SUPER_ADMIN' AND enabled)
            THEN a.detail END AS detail,u.display_name
            """,filter,args);
        sql.append(" ORDER BY a.id DESC LIMIT 26 OFFSET ?");
        args.add(offset(page));
        return db.rows(sql.toString(),args.toArray());
    }
    private StringBuilder platformAuditQuery(String fields,AuditFilter filter,List<Object> args) {
        var sql=new StringBuilder(fields).append(AUDIT_FILTER);
        filter.append(sql,args);
        if (filter.throughId()!=null) { sql.append(" AND a.id<=?"); args.add(filter.throughId()); }
        return sql;
    }
    public Map<String,String> settings() {
        var result=new java.util.HashMap<>(Map.of("brand","ChamNongDai","support","","locale","en",
                "palette","original","stationery","classic","logo",""));
        for(var row:db.rows("SELECT DISTINCT ON(setting_key) setting_key,setting_value FROM platform_setting_history ORDER BY setting_key,id DESC")) {
            if(row.get("setting_value")!=null) result.put((String)row.get("setting_key"),(String)row.get("setting_value"));
        }
        return result;
    }
    public Map<String,Object> maintenanceNotice() {
        return db.rows("""
            SELECT notice_en,notice_km,starts_at,ends_at,pause_registration FROM maintenance_window
            WHERE cancelled_at IS NULL AND starts_at<=now() AND ends_at>now() ORDER BY starts_at DESC LIMIT 1
            """).stream().findFirst().orElse(null);
    }
    public List<Map<String,Object>> windows(long actor) {
        authorize(actor,true);
        return db.rows("SELECT *,cancelled_at IS NULL AND ends_at>now() AS cancellable FROM maintenance_window ORDER BY starts_at DESC,id DESC LIMIT 60");
    }
    @Transactional
    public long scheduleWindow(long actor,java.time.LocalDateTime start,java.time.LocalDateTime end,String en,String km,boolean pause,boolean confirm) {
        authorize(actor,true);
        if(!confirm || start==null || end==null || !end.isAfter(start))throw new IllegalArgumentException("Confirm a maintenance window with a valid end time.");
        var zone=java.time.ZoneId.of("Asia/Phnom_Penh");
        var from=start.atZone(zone).toOffsetDateTime();var until=end.atZone(zone).toOffsetDateTime();
        db.rows("SELECT pg_advisory_xact_lock(3072071)");
        if(db.exists("SELECT 1 WHERE cast(? AS timestamptz)<=now()",until) ||
            db.exists("SELECT id FROM maintenance_window WHERE cancelled_at IS NULL AND starts_at<? AND ends_at>?",until,from))
            throw new IllegalArgumentException("Choose a current or future window that does not overlap.");
        long id=db.insert("INSERT INTO maintenance_window(starts_at,ends_at,notice_en,notice_km,pause_registration,created_by) VALUES(?,?,?,?,?,?)",
            from,until,Rules.text(en,500),Rules.text(km,500),pause,actor);
        audit(actor,"MAINTENANCE_SCHEDULED",id);return id;
    }
    @Transactional
    public void cancelWindow(long actor,long id,boolean confirmed) {
        authorize(actor,true);
        if(!confirmed)throw new IllegalArgumentException("Confirm maintenance cancellation.");
        if(db.update("UPDATE maintenance_window SET cancelled_by=?,cancelled_at=now() WHERE id=? AND cancelled_at IS NULL AND ends_at>now()",actor,id)==1)
            audit(actor,"MAINTENANCE_CANCELLED",id);
    }
    @Transactional
    public List<Map<String,Object>> exportAudit(long actor,String q) {
        return exportAudit(actor,q,"CSV");
    }
    public List<Map<String,Object>> exportAudit(long actor,String q,String format){
        return exportAudit(actor,q,format,AuditFilter.ALL);
    }
    private List<Map<String,Object>> exportAudit(long actor,String q,String format,AuditFilter filter){
        require(actor,"audit.export");
        var args=new java.util.ArrayList<Object>(List.of(q,q));
        var sql=platformAuditQuery("SELECT a.id,a.created_at,a.action,coalesce(u.display_name,'') AS actor ",filter,args);
        var rows=db.rows(sql.append(" ORDER BY a.id DESC").toString(),args.toArray());
        audit(actor,"PLATFORM_AUDIT_EXPORTED",ExportAudit.detail("PLATFORM_AUDIT",format,rows.size(),Map.of("q",q,"criteria",filter)));
        return rows;
    }
    @Transactional
    public void setting(long actor,String key,String value,boolean reset) {
        authorize(actor,true);
        Rules.choice(key,"brand","support","locale","palette","stationery");
        value=reset?null:switch(key) {
            case "brand" -> Rules.text(value,48);
            case "support" -> email(value);
            case "palette" -> Rules.choice(value,"original","rose","forest","indigo","charcoal");
            case "stationery" -> Rules.choice(value,"classic","ruled","compact");
            default -> Rules.choice(value,"en","km");
        };
        recordSetting(actor, key, value);
        if("locale".equals(key))ScopedSettings.remember(db,"PLATFORM",0,actor,key,value);
    }

    @Transactional
    public void publishLogo(long actor, org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        authorize(actor, true);
        if (file.getSize() > 1048576) throw new IllegalArgumentException("Choose a logo up to 1 MB");
        var image = PrivateImageService.decode(file);
        if (image.width() > 1024 || image.height() > 1024 || image.bytes().length > 1048576)
            throw new IllegalArgumentException("Choose a logo up to 1024 pixels per side and 1 MB");
        var id = java.util.UUID.randomUUID();
        db.update("INSERT INTO platform_logo(id,content_type,content,uploaded_by) VALUES(?,?,?,?)",
                id, image.type(), image.bytes(), actor);
        recordSetting(actor, "logo", id.toString());
    }

    @Transactional
    public void resetLogo(long actor, boolean confirmed) {
        authorize(actor, true);
        if (!confirmed) throw new IllegalArgumentException("Confirm restoring the default logo");
        recordSetting(actor, "logo", null);
    }

    public java.util.Optional<Map<String,Object>> publishedLogo() {
        return db.rows("""
                SELECT content_type,content FROM platform_logo WHERE id=(
                    SELECT setting_value::uuid FROM platform_setting_history
                    WHERE setting_key='logo' ORDER BY id DESC LIMIT 1)
                """).stream().findFirst();
    }

    private void recordSetting(long actor, String key, String value) {
        long id=db.insert("INSERT INTO platform_setting_history(setting_key,setting_value,actor_id) VALUES(?,?,?)",key,value,actor);
        audit(actor,"PLATFORM_SETTING_CHANGED",id);
    }
    public List<Map<String,Object>> settingHistory(long actor) {
        authorize(actor,true);
        return db.rows("""
            SELECT h.*,u.display_name,lag(h.setting_value) OVER(PARTITION BY h.setting_key ORDER BY h.id) AS previous_value
            FROM platform_setting_history h JOIN app_user u ON u.id=h.actor_id
            ORDER BY h.id DESC LIMIT 100
            """);
    }
    public List<Map<String,Object>> plans(long actor) {
        authorize(actor,true);
        var rows=db.rows("SELECT *,array_to_string(optional_features,',') AS feature_codes FROM plan_version ORDER BY id DESC LIMIT 100");
        for(var row:rows) row.put("included",PlanEntitlements.decode((String)row.get("feature_codes")));
        return rows;
    }
    @Transactional
    public void plan(long actor,String code,String amount,String currency,String period,String details,int events,int guests,int staff,int exports) {
        plan(actor,code,amount,currency,period,details,events,guests,staff,exports,0,0);
    }
    @Transactional
    public void plan(long actor,String code,String amount,String currency,String period,String details,int events,int guests,int staff,int exports,int trialDays,int invoiceDays) {
        savePlan(actor,null,code,amount,currency,period,details,events,guests,staff,exports,trialDays,invoiceDays);
    }
    public Map<String,Object> planDraft(long actor,long id) {
        authorize(actor,true);
        var draft=db.one("""
            SELECT *,array_to_string(optional_features,',') AS feature_codes FROM plan_version
            WHERE id=? AND published_at IS NULL AND retired_at IS NULL
            """,id);
        draft.put("included",PlanEntitlements.decode((String)draft.get("feature_codes")));
        return draft;
    }
    @Transactional
    public void savePlan(long actor,Long version,String code,String amount,String currency,String period,String details,int events,int guests,int staff,int exports,int trialDays,int invoiceDays) {
        savePlan(actor,version,code,amount,currency,period,details,events,guests,staff,exports,trialDays,invoiceDays,null);
    }
    @Transactional
    public void savePlan(long actor,Long version,String code,String amount,String currency,String period,String details,int events,int guests,int staff,int exports,int trialDays,int invoiceDays,List<String> features) {
        authorize(actor,true);
        String featureCodes=features==null?null:PlanEntitlements.encode(features);
        Rules.choice(code,"FREE","PERSONAL","PRO","BUSINESS");
        Rules.choice(period,"MONTH","YEAR","EVENT");
        BigDecimal price = Rules.money(amount,currency,false);
        if ((code.equals("FREE") && price.signum()!=0) || Math.min(Math.min(events,guests),Math.min(staff,exports))<0 || trialDays<0 || trialDays>365 || invoiceDays<0 || invoiceDays>365)
            throw new IllegalArgumentException("Check plan price and limits");
        details=Rules.text(details,1200);
        if(version!=null) {
            if(db.update("""
                UPDATE plan_version SET code=?,price=?,currency=?,period=?,details=?,event_limit=?,guest_limit=?,staff_limit=?,export_limit=?,trial_days=?,invoice_due_days=?,
                    optional_features=coalesce(string_to_array(?,','),optional_features)
                WHERE id=? AND published_at IS NULL AND retired_at IS NULL
                """,code,price,currency,period,details,events,guests,staff,exports,trialDays,invoiceDays,featureCodes,version)!=1)
                throw new IllegalArgumentException("Only an unpublished draft can be edited.");
            audit(actor,"PLAN_DRAFT_UPDATED",version);return;
        }
        long id=db.insert("""
            INSERT INTO plan_version(code,price,currency,period,details,event_limit,guest_limit,staff_limit,export_limit,author_id,trial_days,invoice_due_days,optional_features)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,string_to_array(?,','))
            """,code,price,currency,period,details,events,guests,staff,exports,actor,trialDays,invoiceDays,featureCodes);
        audit(actor,"PLAN_DRAFT",id);
    }
    @Transactional
    public void publishPlan(long actor,long id,boolean retire) {
        authorize(actor,true);
        db.rows("SELECT pg_advisory_xact_lock(972013)");
        var plan = db.one("SELECT code,published_at,retired_at FROM plan_version WHERE id=? FOR UPDATE",id);
        if (retire) {
            if (db.update("UPDATE plan_version SET retired_at=now() WHERE id=? AND retired_at IS NULL",id)==1)
                audit(actor,"PLAN_RETIRED",id);
        } else if (plan.get("published_at")==null && plan.get("retired_at")==null) {
            db.update("UPDATE plan_version SET retired_at=now() WHERE code=? AND published_at IS NOT NULL AND retired_at IS NULL",plan.get("code"));
            db.update("UPDATE plan_version SET published_at=now() WHERE id=?",id);
            audit(actor,"PLAN_PUBLISHED",id);
        }
    }
}

