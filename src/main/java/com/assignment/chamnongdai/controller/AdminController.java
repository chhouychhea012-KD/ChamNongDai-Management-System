package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;
@Controller @RequestMapping("/admin")
public class AdminController {
    private final Store db;private final Access access;private final AccountService accounts;private final WeddingService weddings;
    private final PlatformService platform;
    private final AdminDirectory directory;
    private final BackupStatus backupStatus;
    private final OperationsHealth health;
    private final IdentityService identity;
    private final SuperAdminOverview overview;
    public AdminController(Store db,Access access,AccountService accounts,WeddingService weddings,PlatformService platform,IdentityService identity,AdminDirectory directory,BackupStatus backupStatus,OperationsHealth health,SuperAdminOverview overview) {
        this.overview=overview;
        this.health=health;
        this.directory=directory;this.backupStatus=backupStatus;
        this.db=db; this.access=access; this.accounts=accounts; this.weddings=weddings; this.platform=platform; this.identity=identity;
    }
    @GetMapping public String index(Principal principal,Model model,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="") String role,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="newest") String sort,
        @RequestParam(defaultValue="") String section) {
        access.admin(principal,false);
        Rules.choice(section,"","overview","users");
        boolean defaultOverview = section.isEmpty() && q.isBlank() && role.isBlank() && status.isBlank()
            && page==1 && "newest".equals(sort) && "SUPER_ADMIN".equals(access.user(principal).get("role"));
        if ("overview".equals(section) || defaultOverview) {
            access.admin(principal,true);
            model.addAllAttributes(overview.load(access.id(principal)));
            return "admin/overview";
        }
        model.addAttribute("stats",db.one("""
            SELECT (SELECT count(*) FROM app_user) AS users,(SELECT count(*) FROM wedding) AS weddings,
            (SELECT count(*) FROM workspace) AS workspaces,(SELECT count(*) FROM app_user WHERE enabled) AS enabled,
            (SELECT count(*) FROM support_ticket WHERE status<>'RESOLVED') AS waiting,
            (SELECT count(*) FROM workspace_subscription WHERE status IN ('TRIAL','ACTIVE') AND (ends_at IS NULL OR ends_at>now())) AS subscriptions,
            (SELECT count(*) FROM app_user WHERE created_at>=now()-interval '7 days') AS new_users
            """));
        model.addAttribute("states",db.rows("SELECT status,count(*) AS total FROM wedding GROUP BY status ORDER BY status"));
        model.addAttribute("registrations",db.rows("""
            WITH days AS (SELECT (now() AT TIME ZONE 'Asia/Phnom_Penh')::date - n AS day FROM generate_series(0,6) n)
            SELECT d.day, count(u.id) AS total, greatest(1, max(count(u.id)) OVER ()) AS peak
            FROM days d LEFT JOIN app_user u
            ON u.created_at >= (d.day::timestamp AT TIME ZONE 'Asia/Phnom_Penh')
            AND u.created_at < ((d.day+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh') GROUP BY d.day ORDER BY d.day
            """));
        var users=platform.directory(access.id(principal),q,role,status,page,sort);
        model.addAttribute("sort",sort);
        model.addAttribute("users",users.stream().limit(25).toList());
        model.addAttribute("hasNext",users.size()>25);
        model.addAttribute("q",q); model.addAttribute("role",role); model.addAttribute("status",status); model.addAttribute("page",Math.max(page,1));
        model.addAttribute("mailAvailable",identity.mailAvailable());
        model.addAttribute("exportUsers",platform.permitted(access.id(principal),"directory.export"));
        model.addAttribute("readAudit",platform.permitted(access.id(principal),"audit.read"));
        model.addAttribute("exportAudit",platform.permitted(access.id(principal),"audit.export"));
        return "admin/index";
    }
    @PostMapping("/users/create")
    public String create(@RequestParam String name,@RequestParam String email,@RequestParam String role,Principal principal,RedirectAttributes flash) {
        access.admin(principal,true);
        try { identity.invite(access.id(principal),name,email,role); flash.addFlashAttribute("success","Account invitation sent."); }
        catch (IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        catch (org.springframework.dao.DataIntegrityViolationException ex) { flash.addFlashAttribute("error","Account could not be created."); }
        return "redirect:/admin";
    }
    @GetMapping("/support") public String support(Principal p,Model m,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="1") int page) {
        var rows=platform.tickets(access.id(p),status,page);
        m.addAttribute("rows",rows.stream().limit(25).toList()); m.addAttribute("hasNext",rows.size()>25);
        m.addAttribute("page",Math.max(page,1)); m.addAttribute("status",status);
        return "admin/support";
    }
    @GetMapping("/settings") public String settings(Principal p,Model m) {
        long actor=access.id(p);m.addAttribute("history",platform.settingHistory(actor));m.addAttribute("windows",platform.windows(actor));return "admin/settings";
    }
    @PostMapping("/settings/maintenance")
    public String maintenance(Principal p,@RequestParam java.time.LocalDateTime start,@RequestParam java.time.LocalDateTime end,
            @RequestParam String en,@RequestParam String km,@RequestParam(defaultValue="false") boolean pause,
            @RequestParam(defaultValue="false") boolean confirmed) {
        platform.scheduleWindow(access.id(p),start,end,en,km,pause,confirmed);return "redirect:/admin/settings";
    }
    @PostMapping("/settings/maintenance/{id}/cancel")
    public String cancelMaintenance(Principal p,@PathVariable long id,@RequestParam(defaultValue="false") boolean confirmed) {
        platform.cancelWindow(access.id(p),id,confirmed);return "redirect:/admin/settings";
    }
    @PostMapping("/settings") public String setting(Principal p,@RequestParam String key,@RequestParam(defaultValue="") String value,
            @RequestParam(defaultValue="false") boolean reset, @RequestParam(defaultValue="false") boolean confirmed) {
        if (reset && !confirmed) throw new IllegalArgumentException("Confirm restoring the default platform setting");
        platform.setting(access.id(p),key,value,reset);return "redirect:/admin/settings";
    }
    @GetMapping("/health") public String health(Principal p,Model m) {
        access.admin(p,false);m.addAttribute("schema",db.one("SELECT * FROM platform_schema_health"));
        m.addAttribute("backup",backupStatus.inspect());
        m.addAttribute("alerts",health.alerts());
        m.addAttribute("pending",db.one("SELECT count(*) AS n FROM notice_outbox WHERE delivered_at IS NULL").get("n"));
        m.addAttribute("mailAvailable",identity.mailAvailable());return "admin/health";
    }
    @GetMapping("/support/{id}") public String ticket(@PathVariable long id,Principal p,Model m) {
        long actor=access.id(p); m.addAttribute("ticket",platform.ticket(actor,id)); m.addAttribute("notes",platform.notes(actor,id));
        m.addAttribute("supportStaff",db.rows("SELECT id,display_name FROM app_user WHERE enabled AND role IN ('ADMIN','SUPER_ADMIN') ORDER BY display_name,id"));
        return "admin/ticket";
    }
    @PostMapping("/support/{id}") public String triage(@PathVariable long id,@RequestParam String status,@RequestParam String note,
            @RequestParam(defaultValue="false") boolean assign,@RequestParam(required=false) Long assigned,Principal p) {
        long actor=access.id(p);platform.triage(actor,id,status,note,assign?Long.valueOf(actor):assigned); return "redirect:/admin/support/"+id;
    }
    @GetMapping("/content") public String content(Principal p,Model m) { m.addAttribute("docs",platform.documents(access.id(p))); return "admin/content"; }
    @PostMapping("/content") public String draft(Principal p,@RequestParam String page,@RequestParam String locale,@RequestParam String title,@RequestParam String body) {
        platform.draft(access.id(p),page,locale,title,body); return "redirect:/admin/content";
    }
    @PostMapping("/content/{id}/publish") public String publish(@PathVariable long id,Principal p) {
        platform.publish(access.id(p),id); return "redirect:/admin/content";
    }
    @GetMapping("/plans") public String plans(Principal p,Model m,@RequestParam(required=false) Long edit) {
        long actor=access.id(p);m.addAttribute("plans",platform.plans(actor));
        m.addAttribute("featureCatalog",com.assignment.chamnongdai.service.PlanEntitlements.CATALOG);
        if(edit!=null)m.addAttribute("draft",platform.planDraft(actor,edit));return "admin/plans";
    }
    @PostMapping("/plans") public String plan(Principal p,@RequestParam String code,@RequestParam String price,@RequestParam String currency,
            @RequestParam String period,@RequestParam String details,@RequestParam int events,@RequestParam int guests,@RequestParam int staff,@RequestParam int exports,@RequestParam(defaultValue="0") int trialDays,@RequestParam(defaultValue="0") int invoiceDays,@RequestParam(required=false) Long version,
            @RequestParam(required=false) java.util.List<String> features,@RequestParam(defaultValue="false") boolean configureFeatures) {
        var choices=features!=null?features:configureFeatures?java.util.List.<String>of():null;
        platform.savePlan(access.id(p),version,code,price,currency,period,details,events,guests,staff,exports,trialDays,invoiceDays,choices); return "redirect:/admin/plans";
    }
    @PostMapping("/plans/{id}/publish") public String publishPlan(Principal p,@PathVariable long id,@RequestParam(defaultValue="false") boolean retire) {
        platform.publishPlan(access.id(p),id,retire); return "redirect:/admin/plans";
    }
    @GetMapping("/directory") public String directory(Principal p,Model m,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page) {
        access.admin(p,false);
        boolean contacts=platform.permitted(access.id(p),"directory.contact");
        m.addAttribute("contacts",contacts);
        var directory=db.rows("""
            SELECT s.name AS workspace,w.name AS event,w.status,u.display_name AS owner,
            CASE WHEN ? THEN u.email END AS workspace_email,eu.display_name AS event_owner,CASE WHEN ? THEN eu.email END AS event_email FROM workspace s
            JOIN app_user u ON u.id=s.owner_id LEFT JOIN wedding w ON w.workspace_id=s.id
            LEFT JOIN app_user eu ON eu.id=w.owner_id
            WHERE strpos(lower(s.name),lower(?))>0 OR strpos(lower(w.name),lower(?))>0
            ORDER BY s.id DESC,w.id DESC LIMIT 26 OFFSET ?
            """,contacts,contacts,q,q,PlatformService.offset(page));
        m.addAttribute("rows",directory.stream().limit(25).toList()); m.addAttribute("hasNext",directory.size()>25);
        m.addAttribute("q",q); m.addAttribute("page",Math.max(page,1)); return "admin/directory";
    }
    @PostMapping("/users/{id}/name")
    @Transactional
    public String rename(@PathVariable long id, @RequestParam String name, Principal principal, RedirectAttributes flash) {
        access.admin(principal, false);
        var target = db.one("SELECT role FROM app_user WHERE id=? FOR UPDATE", id);
        if ("SUPER_ADMIN".equals(target.get("role")) ||
                ("ADMIN".equals(target.get("role")) && !"SUPER_ADMIN".equals(access.user(principal).get("role")))) {
            throw new org.springframework.security.access.AccessDeniedException("Protected account");
        }
        accounts.rename(access.id(principal), id, name);
        flash.addFlashAttribute("success", "Account updated.");
        return "redirect:/admin";
    }

    @PostMapping("/users/{id}/status")
    public String status(@PathVariable long id,@RequestParam boolean enabled,@RequestParam(defaultValue="") String reason,Principal p,RedirectAttributes f) {
        try { platform.status(access.id(p),id,enabled,reason); f.addFlashAttribute("success","Account updated"); }
        catch(IllegalArgumentException ex) { f.addFlashAttribute("error",ex.getMessage()); }
        return "redirect:/admin";
    }
    @GetMapping("/audit")
    public String audit(Principal p,Model m,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page,
                        @ModelAttribute("filter") AuditFilter filter) {
        long actor=access.id(p);
        if (filter.throughId()==null) filter=new AuditFilter(filter.action(),filter.actor(),filter.module(),
            filter.target(),filter.from(),filter.until(),platform.auditCutoff(actor));
        m.addAttribute("filter",filter);
        var rows=platform.auditTrail(actor,q,page,filter);
        m.addAttribute("auditCount",platform.auditCount(actor,q,filter));
        m.addAttribute("exportAudit",platform.permitted(access.id(p),"audit.export"));
        m.addAttribute("rows",rows.stream().limit(25).toList());m.addAttribute("hasNext",rows.size()>25);
        m.addAttribute("q",q);m.addAttribute("page",Math.max(page,1));return "admin/audit";
    }
    @PostMapping("/users/bulk/preview")
    public String preview(Principal p,Model m,@RequestParam java.util.List<Long> ids,@RequestParam boolean enabled,@RequestParam String reason) {
        m.addAttribute("targets",platform.bulkTargets(access.id(p),ids));m.addAttribute("enabled",enabled);m.addAttribute("reason",Rules.text(reason,240));
        return "admin/bulk";
    }
    @PostMapping("/users/bulk/apply")
    public String apply(Principal p,@RequestParam java.util.List<Long> ids,@RequestParam boolean enabled,@RequestParam String reason) {
        platform.bulk(access.id(p),ids,enabled,reason);return "redirect:/admin";
    }
    @GetMapping("/users/export/{format}")
    public org.springframework.http.ResponseEntity<byte[]> export(Principal p,@PathVariable String format,@RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="") String role,@RequestParam(defaultValue="") String status,
            @RequestParam(defaultValue="newest") String sort) throws java.io.IOException {
        Rules.choice(format,"xlsx","csv");
        var filter=new com.assignment.chamnongdai.service.ExportAudit.Users(q,role,status,sort);
        return download(format,"accounts",platform.userFile(access.id(p),filter,format));
    }
    @GetMapping("/audit/export/{format}")
    public org.springframework.http.ResponseEntity<byte[]> exportAudit(Principal p,@PathVariable String format,@RequestParam(defaultValue="") String q,@ModelAttribute AuditFilter filter) throws java.io.IOException {
        Rules.choice(format,"xlsx","csv");
        return download(format,"platform-audit",platform.auditFile(access.id(p),q,format,filter));
    }
    private static org.springframework.http.ResponseEntity<byte[]> download(String format,String name,byte[] body) {
        String type="xlsx".equals(format)?"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":"text/csv;charset=UTF-8";
        return org.springframework.http.ResponseEntity.ok().header("Content-Disposition","attachment; filename="+name+"."+format)
            .header("Content-Type",type).cacheControl(org.springframework.http.CacheControl.noStore()).body(body);
    }
    @GetMapping("/users/{id:\\d+}")
    public String detail(@PathVariable long id,@RequestParam(defaultValue="1") int page,Principal p,Model model) {
        model.addAllAttributes(directory.detail(access.id(p),id,page));return "admin/account";
    }
    @PostMapping("/users/{id}/profile")
    public String profile(@PathVariable long id,@RequestParam String name,@RequestParam(defaultValue="") String khmer,
        @RequestParam(defaultValue="") String phone,@RequestParam(defaultValue="") String address,Principal p) {
        directory.update(access.id(p),id,name,khmer,phone,address);return "redirect:/admin/users/"+id;
    }
    @PostMapping("/users/{id}/invitation/revoke")
    public String revokeInvitation(@PathVariable long id,Principal p) {
        identity.revokeInvitation(access.id(p),id);return "redirect:/admin/users/"+id;
    }
    @PostMapping("/users/{id}/role")
    public String role(@PathVariable long id,@RequestParam String role,@RequestParam String reason,Principal p) {
        directory.role(access.id(p),id,role,reason);return "redirect:/admin/users/"+id;
    }
    @PostMapping("/users/{id}/grants")
    public String grant(@PathVariable long id,@RequestParam String key,@RequestParam boolean granted,@RequestParam String reason,Principal p) {
        platform.delegate(access.id(p),id,key,granted,reason);return "redirect:/admin/users/"+id;
    }
}

