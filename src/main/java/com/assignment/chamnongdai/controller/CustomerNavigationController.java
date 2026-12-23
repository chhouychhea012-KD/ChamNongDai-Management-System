package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.CustomerNavigation;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class CustomerNavigationController {
    private final Access access;
    private final CustomerNavigation navigation;
    public CustomerNavigationController(Access access,CustomerNavigation navigation) { this.access=access; this.navigation=navigation; }
    @PostMapping("/navigation/context")
    public String select(@RequestParam(required=false) Long eventId,@RequestParam(required=false) Long workspaceId,
                         Principal principal,HttpServletRequest request) {
        return "redirect:"+navigation.select(access.id(principal),eventId,workspaceId,request);
    }
}
