package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
@ControllerAdvice
public class ViewAdvice {
    private final Access access;
    private final com.assignment.chamnongdai.service.PlatformService platform;
    private final com.assignment.chamnongdai.service.ScopedSettings settings;
    public ViewAdvice(Access access,com.assignment.chamnongdai.service.PlatformService platform,
                      com.assignment.chamnongdai.service.ScopedSettings settings){this.access=access;this.platform=platform;this.settings=settings;}
    @ModelAttribute("siteSettings") public java.util.Map<String,String> siteSettings(){return platform.settings();}
    @ModelAttribute("maintenanceNotice") public java.util.Map<String,Object> maintenanceNotice(){return platform.maintenanceNotice();}
    @ModelAttribute("languagePage")
    public String languagePage(jakarta.servlet.http.HttpServletRequest request) {
        String path=request.getServletPath();
        return languageReturnPath(path);
    }
    static String languageReturnPath(String path) {
        if(path==null || path.length()>240) return "/";
        if(java.util.Set.of("/","/about","/features","/help","/faq","/pricing","/contact","/terms","/privacy-policy",
            "/register","/login","/profile","/profile/settings","/dashboard","/calendar","/notifications","/shared-receipt","/forgot-password","/resend-verification").contains(path)) return path;
        return path.matches("/(?:admin|events|workspaces|account)(?:/[a-zA-Z0-9_-]+)*")?path:"/";
    }
    @ModelAttribute
    public void currentUser(Principal principal, Model model, jakarta.servlet.http.HttpServletRequest request) {
        if (principal == null) return;
        try {
            var user = new java.util.HashMap<>(access.user(principal));
            user.putAll(settings.requestValues(request));
            model.addAttribute("currentUser", user);
            String path = request.getServletPath();
            if ((path.equals("/admin") || path.startsWith("/admin/"))
                    && java.util.Set.of("ADMIN", "SUPER_ADMIN").contains(user.get("role"))) {
                long actor = ((Number)user.get("id")).longValue();
                model.addAttribute("adminArea", true);
                String adminSection = request.getParameter("section");
                if (path.equals("/admin")) adminSection = adminSection == null || adminSection.isBlank() ? "overview" : adminSection;
                else adminSection = path.substring("/admin/".length()).split("/")[0];
                model.addAttribute("adminSection", adminSection);
                model.addAttribute("readAudit", platform.permitted(actor, "audit.read"));
                model.addAttribute("exportAudit", platform.permitted(actor, "audit.export"));
            }
        } catch (AccessDeniedException ignored) {
            // Anonymous error pages also use the shared header.
        }
    }
    @ExceptionHandler(AccessDeniedException.class) @ResponseStatus(HttpStatus.FORBIDDEN) public String denied(){return "error/403";}
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public String uploadTooLarge(Model model) {
        model.addAttribute("error", "This upload exceeds the server file size limit. Choose a smaller file and try again.");
        return "error/400";
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST) public String invalid(IllegalArgumentException e,Model m){m.addAttribute("error",e.getMessage());return "error/400";}
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String conflict(org.springframework.dao.DataIntegrityViolationException ex,Model model) {
        String message=ex.getMostSpecificCause().getMessage();
        model.addAttribute("error",message!=null && (message.contains("Plan limit reached") || message.contains("Subscription is inactive"))?
            "This workspace has reached its plan limit or its subscription has ended. The owner can review workspace billing.":
            "This change conflicts with an existing record. Review the details and try again.");
        return "error/400";
    }
}
