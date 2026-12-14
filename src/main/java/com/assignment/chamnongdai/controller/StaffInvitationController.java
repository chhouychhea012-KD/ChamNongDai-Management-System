package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.StaffInvitationService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
public class StaffInvitationController {
    private final Access access;
    private final StaffInvitationService invitations;
    public StaffInvitationController(Access access,StaffInvitationService invitations){this.access=access;this.invitations=invitations;}
    @PostMapping("/events/{event}/team/invite")
    public String invite(@PathVariable long event,@RequestParam String email,@RequestParam String role,Principal p,RedirectAttributes flash) {
        flash.addFlashAttribute("staffCode",invitations.invite(event,access.id(p),email,role));
        return "redirect:/events/"+event+"/team";
    }
    @PostMapping("/events/{event}/team/invitations/revoke")
    public String revoke(@PathVariable long event,@RequestParam long invite,Principal p) {
        invitations.revoke(event,access.id(p),invite);
        return "redirect:/events/"+event+"/team";
    }
    @PostMapping("/staff-invitations/respond")
    public String respond(@RequestParam String code,@RequestParam boolean accept,Principal p) {
        Long id=invitations.respond(access.id(p),code.strip(),accept);
        return id==null?"redirect:/dashboard":"redirect:/events/"+id;
    }
}
