package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.ProfileRetention;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/admin/settings/retention")
public class ProfileRetentionController {
    private final ProfileRetention retention;
    private final Access access;

    public ProfileRetentionController(ProfileRetention retention,Access access) {
        this.retention=retention; this.access=access;
    }
    @GetMapping
    public String review(Principal principal,Model model) {
        model.addAllAttributes(retention.review(access.id(principal)));
        return "admin/retention";
    }
    @PostMapping("/{id}")
    public String redact(@PathVariable long id,@RequestParam(defaultValue="false") boolean confirmed,Principal principal) {
        retention.redact(access.id(principal),id,confirmed);
        return "redirect:/admin/settings/retention";
    }
}
