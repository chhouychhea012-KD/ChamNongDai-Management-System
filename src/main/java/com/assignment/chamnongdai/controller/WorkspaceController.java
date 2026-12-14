package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.WorkspaceService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/workspaces")
public class WorkspaceController {
    private final WorkspaceService spaces;
    private final Access access;
    private final Store db;
    private final com.assignment.chamnongdai.service.DashboardService dashboard;
    public WorkspaceController(WorkspaceService spaces, Access access, Store db, com.assignment.chamnongdai.service.DashboardService dashboard) {
        this.spaces=spaces; this.dashboard=dashboard;
        this.access=access;
        this.db=db;
    }

    @GetMapping
    public String index(Principal principal, Model model) {
        long actor=access.id(principal);
        model.addAttribute("spaces",spaces.directory(actor));
        model.addAttribute("invites",db.rows("""
            SELECT i.id,w.name,i.role,i.expires_at FROM workspace_invite i JOIN workspace w ON w.id=i.workspace_id
            JOIN app_user u ON u.email=i.email WHERE u.id=? AND i.status='PENDING' AND i.expires_at>now()
            AND u.enabled AND u.verified_at IS NOT NULL AND NOT w.archived AND i.token_digest IS NOT NULL ORDER BY i.id DESC
            """,actor));
        return "workspace/index";
    }

    @PostMapping
    public String create(@ModelAttribute WorkspaceService.Profile form, Principal principal) {
        return "redirect:/workspaces/"+spaces.create(access.id(principal),form);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable long id, Principal principal, Model model,
                         @RequestParam(required=false) java.util.List<Long> event) {
        long actor=access.id(principal);
        var space=spaces.scope(id,actor,false);
        model.addAttribute("space",space);
        model.addAllAttributes(dashboard.workspaceTotals(actor,id,event==null?java.util.List.of():event));
        var brands=db.rows("SELECT brand_name,business_note,logo IS NOT NULL AS has_logo FROM workspace_brand_profile WHERE workspace_id=?",id);
        model.addAttribute("branding",brands.isEmpty()?java.util.Map.of():brands.getFirst());
        model.addAttribute("events",db.rows("""
            SELECT w.id,w.name,w.status,w.event_date FROM wedding w LEFT JOIN event_member m
            ON m.event_id=w.id AND m.user_id=? WHERE w.workspace_id=? AND (w.owner_id=? OR m.user_id IS NOT NULL)
            ORDER BY w.event_date DESC,w.id
            """,actor,id,actor));
        if(!"MEMBER".equals(space.get("access_role"))) {
            model.addAttribute("members",db.rows("""
                SELECT u.display_name,m.* FROM workspace_member m JOIN app_user u ON u.id=m.user_id
                WHERE m.workspace_id=? ORDER BY u.display_name,u.id
                """,id));
            model.addAttribute("invites",db.rows("SELECT id,email,role,expires_at,expires_at<=now() AS expired,token_digest IS NULL AS legacy FROM workspace_invite WHERE workspace_id=? AND status='PENDING' ORDER BY id",id));
        }
        model.addAttribute("transfers",db.rows("""
            SELECT t.id,u.display_name,t.recipient FROM workspace_transfer t JOIN app_user u ON u.id=t.recipient
            WHERE t.workspace_id=? AND t.status='PENDING' AND t.expires_at>now() AND (t.requested_by=? OR t.recipient=?)
            """,id,actor,actor));
        model.addAttribute("actor",actor);
        return "workspace/detail";
    }

    @PostMapping("/{id}/profile")
    public String profile(@PathVariable long id,@ModelAttribute WorkspaceService.Profile form,Principal principal) {
        spaces.edit(id,access.id(principal),form);
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/branding")
    public String branding(@PathVariable long id,Principal p,@RequestParam(defaultValue="") String brand,
            @RequestParam(defaultValue="") String business,@RequestParam(defaultValue="false") boolean remove,
            @RequestParam(required=false) org.springframework.web.multipart.MultipartFile logo) throws java.io.IOException {
        spaces.branding(id,access.id(p),brand,business,remove,logo);
        return "redirect:/workspaces/"+id;
    }
    @GetMapping("/{id}/logo")
    public org.springframework.http.ResponseEntity<byte[]> logo(@PathVariable long id,Principal p) {
        spaces.scope(id,access.id(p),false);
        var images=db.rows("SELECT logo,media_type FROM workspace_brand_profile WHERE workspace_id=? AND logo IS NOT NULL",id);
        if(images.isEmpty())return org.springframework.http.ResponseEntity.notFound().build();
        var image=images.getFirst();
        return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
            .contentType(org.springframework.http.MediaType.parseMediaType((String)image.get("media_type"))).body((byte[])image.get("logo"));
    }
    @PostMapping("/{id}/invite")
    public String invite(@PathVariable long id,@RequestParam String email,@RequestParam String role,Principal principal,RedirectAttributes flash) {
        flash.addFlashAttribute("workspaceInviteCode",spaces.invite(id,access.id(principal),email,role));
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/invitations/{invite}/reissue")
    public String reissue(@PathVariable long id,@PathVariable long invite,Principal principal,RedirectAttributes flash) {
        flash.addFlashAttribute("workspaceInviteCode",spaces.reissue(id,access.id(principal),invite));
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/invitations/{invite}")
    public String respond(@PathVariable long invite,@RequestParam boolean accept,@RequestParam(required=false) String code,Principal principal) {
        spaces.respond(invite,access.id(principal),accept,code);
        return "redirect:/workspaces";
    }
    @PostMapping("/{id}/revoke")
    public String revoke(@PathVariable long id,@RequestParam long invite,Principal principal) {
        spaces.revoke(id,access.id(principal),invite);
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/member")
    public String member(@PathVariable long id,@RequestParam long member,@RequestParam String action,Principal principal) {
        spaces.member(id,access.id(principal),member,action);
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/transfer")
    public String transfer(@PathVariable long id,@RequestParam long recipient,@RequestParam String password,Principal p) {
        spaces.transfer(id,access.id(p),recipient,password);
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/transfer/decide")
    public String decide(@PathVariable long id,@RequestParam long transfer,@RequestParam String decision,Principal p) {
        spaces.decideTransfer(id,access.id(p),transfer,decision);
        return "redirect:/workspaces/"+id;
    }
    @PostMapping("/{id}/archive")
    public String archive(@PathVariable long id,Principal principal) {
        spaces.archive(id,access.id(principal));
        return "redirect:/workspaces/"+id;
    }
}
