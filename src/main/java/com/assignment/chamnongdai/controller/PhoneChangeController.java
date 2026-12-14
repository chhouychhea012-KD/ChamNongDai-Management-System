package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.security.SecurityConfig;
import com.assignment.chamnongdai.service.PhoneChangeService;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/account/phone")
public class PhoneChangeController {
    private final Access access;private final PhoneChangeService phones;
    public PhoneChangeController(Access access,PhoneChangeService phones){this.access=access;this.phones=phones;}
    private UUID session(HttpServletRequest request){
        var session=request.getSession(false);
        if(session!=null && session.getAttribute(SecurityConfig.LOGIN_KEY) instanceof UUID key)return key;
        throw new AccessDeniedException("Sign in again.");
    }
    @GetMapping
    public String page(Principal actor,HttpServletRequest request,Model model){
        model.addAllAttributes(phones.page(access.id(actor),session(request)));
        return "dashboard/phone";
    }
    @PostMapping("/request")
    public String request(Principal actor,HttpServletRequest request,@RequestParam String number,@RequestParam String password,RedirectAttributes flash){
        boolean accepted=phones.request(access.id(actor),session(request),number,password);
        flash.addFlashAttribute("phoneOutcome",accepted?"accepted":"unconfirmed");
        return "redirect:/account/phone";
    }
    @PostMapping("/confirm")
    public String confirm(Principal actor,HttpServletRequest request,@RequestParam UUID intent,@RequestParam String code,RedirectAttributes flash){
        if(!phones.confirm(access.id(actor),session(request),intent,code)){
            flash.addFlashAttribute("phoneOutcome","invalid");return "redirect:/account/phone";
        }
        request.getSession().invalidate();SecurityContextHolder.clearContext();
        flash.addFlashAttribute("success","Phone number verified. Sign in again.");
        return "redirect:/login";
    }
}
