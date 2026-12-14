package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.PaperIntakeService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/paper-intake")
public class PaperIntakeController {
    private final Access access;
    private final PaperIntakeService paper;
    public PaperIntakeController(Access access,PaperIntakeService paper) {this.access=access;this.paper=paper;}
    @GetMapping
    public String page(@PathVariable long event,Principal p,Model model) {
        model.addAllAttributes(paper.list(event,access.id(p)));
        return "event/paper-intake";
    }
    @PostMapping
    public String submit(@PathVariable long event,Principal p,@ModelAttribute PaperIntakeService.Entry form) {
        paper.submit(event,access.id(p),form);
        return "redirect:/events/"+event+"/paper-intake";
    }
    @PostMapping("/{id}/review")
    public String review(@PathVariable long event,@PathVariable long id,@RequestParam String decision,
                         @RequestParam(required=false) Long existingGift,@RequestParam String note,Principal p) {
        paper.review(event,access.id(p),id,decision,existingGift,note);
        return "redirect:/events/"+event+"/paper-intake";
    }
    @PostMapping("/{id}/post")
    public String post(@PathVariable long event,@PathVariable long id,Principal p) {
        long gift=paper.post(event,access.id(p),id);
        return "redirect:/events/"+event+"/gifts/"+gift;
    }
}
