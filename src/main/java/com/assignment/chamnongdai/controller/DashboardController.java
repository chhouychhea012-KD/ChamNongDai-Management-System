package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.WorkspaceService;
import com.assignment.chamnongdai.service.AccountService;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
public class DashboardController {
    private final com.assignment.chamnongdai.service.DashboardService overview;
    private final Store db;
    private final Access access;
    private final WorkspaceService spaces;
    private final AccountService accounts;
    private final com.assignment.chamnongdai.service.IdentityService identity;
    public DashboardController(com.assignment.chamnongdai.service.DashboardService overview,Store db,Access access,WorkspaceService spaces,AccountService accounts,com.assignment.chamnongdai.service.IdentityService identity) {
        this.overview=overview; this.identity=identity;
        this.accounts=accounts; this.db=db; this.access=access; this.spaces=spaces;
    }

    @GetMapping("/dashboard")
    public String dashboard(Principal principal,Model model,@RequestParam(defaultValue="") String q,
                            @RequestParam(defaultValue="") String status,@RequestParam(required=false) Long workspace,
                            @RequestParam(defaultValue="") String type,@RequestParam(required=false) LocalDate start,
                            @RequestParam(required=false) LocalDate end,@RequestParam(defaultValue="cards") String view,
                            @RequestParam(defaultValue="1") int page) {
        long actor=access.id(principal);
        model.addAllAttributes(overview.overview(actor,q,status,workspace,type,start,end,page));
        model.addAttribute("types",db.rows("SELECT code,name_en,name_km FROM ceremony_type ORDER BY name_en"));
        model.addAttribute("type",type);
        model.addAttribute("start",start);
        model.addAttribute("end",end);
        model.addAttribute("view","list".equals(view)?"list":"cards");
        model.addAttribute("spaces",spaces.directory(actor));
        model.addAttribute("q",q);
        model.addAttribute("status",status);
        model.addAttribute("workspace",workspace);
        model.addAttribute("page",page);
        return "dashboard/index";
    }

    @GetMapping("/events/new")
    public String create(Principal principal,Model model,@RequestParam(required=false) Long workspace) {
        var available=spaces.directory(access.id(principal)).stream().filter(w ->
            !Boolean.TRUE.equals(w.get("archived")) && !"MEMBER".equals(w.get("access_role"))).toList();
        model.addAttribute("spaces",available);
        model.addAttribute("workspace",workspace);
        model.addAttribute("types",db.rows("SELECT * FROM ceremony_type WHERE active ORDER BY (code='WEDDING') DESC,name_en"));
        return "dashboard/new-event";
    }
    @PostMapping("/events")
    public String create(@ModelAttribute WorkspaceService.EventForm form,@ModelAttribute WorkspaceService.EventDetails details,@RequestParam(required=false) org.springframework.web.multipart.MultipartFile cover,Principal principal,RedirectAttributes flash) throws java.io.IOException {
        try { return "redirect:/events/"+spaces.createEvent(access.id(principal),form,details,cover); }
        catch(IllegalArgumentException e) { flash.addFlashAttribute("error",e.getMessage()); return "redirect:/events/new"; }
    }
    @PostMapping("/events/{id}/duplicate")
    public String duplicate(@PathVariable long id,@RequestParam String name,@RequestParam LocalDate date,Principal principal) {
        return "redirect:/events/"+spaces.duplicate(id,access.id(principal),name,date);
    }
    @PostMapping("/profile")
    public String profileName(@RequestParam String name, Principal principal, RedirectAttributes flash) {
        long actor = access.id(principal);
        try {
            accounts.rename(actor, actor, name);
            flash.addFlashAttribute("success", "Profile updated.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/password")
    public String password(@RequestParam String currentPassword, @RequestParam String newPassword,
                           @RequestParam String confirm, Principal principal, RedirectAttributes flash) {
        try {
            accounts.changePassword(access.id(principal), currentPassword, newPassword, confirm);
            flash.addFlashAttribute("success", "Password changed. Sign in again.");
            return "redirect:/login";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/profile";
    }

    @GetMapping({"/profile","/account/security"}) public String profile(Principal p,Model model){
        long user=access.id(p);
        model.addAttribute("profile",identity.profile(user));
        model.addAttribute("mailAvailable",identity.mailAvailable());
        model.addAttribute("sessions",db.rows("SELECT session_key,created_at,expires_at FROM account_session WHERE user_id=? AND revoked_at IS NULL AND expires_at>now() AND last_seen>now()-interval '30 minutes' ORDER BY created_at DESC",user));
        return "dashboard/profile";
    }
    @PostMapping("/profile/email")
    public String emailChange(Principal p,@RequestParam String email,@RequestParam String password,RedirectAttributes flash) {
        identity.emailChange(access.id(p),email,password);
        flash.addFlashAttribute("success","Check the new address for the verification link.");
        return "redirect:/profile";
    }
    @PostMapping("/profile/close")
    public String close(Principal p,@RequestParam String password,@RequestParam(defaultValue="false") boolean confirm,
            jakarta.servlet.http.HttpServletRequest request) {
        identity.close(access.id(p),password,confirm);
        request.getSession().invalidate();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        return "redirect:/";
    }
    @PostMapping("/profile/avatar")
    public String avatar(Principal p,@RequestParam org.springframework.web.multipart.MultipartFile image) throws java.io.IOException {
        identity.avatar(access.id(p),image);return "redirect:/profile";
    }
    @GetMapping(value="/profile/avatar",produces="image/png")
    public org.springframework.http.ResponseEntity<byte[]> avatar(Principal p) {
        return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(identity.avatar(access.id(p)));
    }
    @PostMapping("/profile/avatar/remove")
    public String removeAvatar(Principal p) {identity.removeAvatar(access.id(p));return "redirect:/profile";}
    @PostMapping("/profile/preferences")
    public String preferences(Principal p,@RequestParam String nameKm,@RequestParam(required=false) String phone,@RequestParam String address,@RequestParam String locale,
            @RequestParam String timezone,jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response) {
        identity.preferences(access.id(p),nameKm,phone,address,locale,timezone);
        var resolver=org.springframework.web.servlet.support.RequestContextUtils.getLocaleResolver(request);
        if(resolver!=null) resolver.setLocale(request,response,java.util.Locale.forLanguageTag(locale));
        return "redirect:/profile";
    }
    @PostMapping("/profile/presentation")
    public String presentation(Principal p,@RequestParam String dates,@RequestParam String numbers,
            @RequestParam(defaultValue="false") boolean large,@RequestParam(defaultValue="false") boolean contrast,
            @RequestParam(defaultValue="false") boolean reduced) {
        identity.presentation(access.id(p),dates,numbers,large,contrast,reduced);
        return "redirect:/profile";
    }
    @PostMapping("/profile/sessions/{key}/revoke")
    public String revoke(Principal p,@PathVariable java.util.UUID key,jakarta.servlet.http.HttpServletRequest request) {
        identity.revoke(access.id(p),key);
        return key.equals(request.getSession().getAttribute(com.assignment.chamnongdai.security.SecurityConfig.LOGIN_KEY))?"redirect:/login":"redirect:/profile";
    }
}


