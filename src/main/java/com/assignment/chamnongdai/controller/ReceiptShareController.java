package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.service.ReceiptShareService;
import com.assignment.chamnongdai.security.Access;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ReceiptShareController {
    private final ReceiptShareService shares;
    private final Access access;
    public ReceiptShareController(ReceiptShareService shares,Access access){this.shares=shares;this.access=access;}
    @PostMapping("/events/{event}/gifts/{gift}/share")
    public String issue(@PathVariable long event,@PathVariable long gift,Principal p,RedirectAttributes flash) {
        flash.addFlashAttribute("receiptCode",shares.issue(event,access.id(p),gift));
        return "redirect:/events/"+event+"/gifts/"+gift;
    }
    @PostMapping("/events/{event}/gifts/{gift}/share/revoke")
    public String revoke(@PathVariable long event,@PathVariable long gift,Principal p,RedirectAttributes flash) {
        shares.revoke(event,access.id(p),gift);
        flash.addFlashAttribute("success","Access revoked.");
        return "redirect:/events/"+event+"/gifts/"+gift;
    }
    @GetMapping("/shared-receipt")
    public String form(){return "public/shared-receipt";}
    @PostMapping("/shared-receipt")
    public String redeem(@RequestParam String code,Model model) {
        model.addAttribute("receipt",shares.redeem(code.strip()));
        return "public/shared-receipt";
    }
}
