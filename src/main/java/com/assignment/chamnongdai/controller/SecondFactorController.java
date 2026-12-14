package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.security.LoginDestination;
import com.assignment.chamnongdai.security.SecurityConfig;
import com.assignment.chamnongdai.service.RequestLimits;
import com.assignment.chamnongdai.service.SecondFactorService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/account/mfa")
public class SecondFactorController {
    private static final String SEED="mfa.enroll.seed",EXPIRY="mfa.enroll.expires",OWNER="mfa.enroll.owner";
    private final Access access; private final RequestLimits limits; private final SecondFactorService factors;
    public SecondFactorController(Access access,RequestLimits limits,SecondFactorService factors) {
        this.access=access; this.limits=limits; this.factors=factors;
    }
    @GetMapping public String page(Principal principal,HttpSession session,Model model,HttpServletResponse response) {
        long actor=access.id(principal);
        if(!Long.valueOf(actor).equals(session.getAttribute(OWNER)) || (session.getAttribute(EXPIRY) instanceof Long expiry && expiry < Instant.now().getEpochSecond())) session.removeAttribute(SEED);
        model.addAttribute("seed",session.getAttribute(SEED)); model.addAttribute("available",factors.available());
        model.addAttribute("enrolled",factors.enrolled(actor)); response.setHeader("Cache-Control","no-store"); response.setHeader("Referrer-Policy","no-referrer");
        return "auth/mfa";
    }
    @PostMapping("/begin") public String begin(@RequestParam String password,Principal principal,HttpSession session,RedirectAttributes flash) {
        long actor=access.id(principal);
        try {
            check(actor);
            session.setAttribute(SEED,factors.begin(actor,password));
            session.setAttribute(OWNER,actor);
            session.setAttribute(EXPIRY,Instant.now().getEpochSecond()+300);
        } catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        return "redirect:/account/mfa";
    }
    @PostMapping("/enroll") public String enroll(Principal principal,HttpSession session,@RequestParam String code,RedirectAttributes flash) {
        long actor=access.id(principal);
        try {
            check(actor);
            if(!Long.valueOf(actor).equals(session.getAttribute(OWNER)) || !(session.getAttribute(EXPIRY) instanceof Long expires) || expires<Instant.now().getEpochSecond()) throw new IllegalArgumentException("Start enrollment again.");
            var codes=factors.enroll(actor,(UUID)session.getAttribute(SecurityConfig.LOGIN_KEY),(String)session.getAttribute(SEED),code);
            session.removeAttribute(SEED); session.removeAttribute(EXPIRY); session.removeAttribute(OWNER);
            flash.addFlashAttribute("codes",codes);
        } catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        return "redirect:/account/mfa";
    }
    @PostMapping("/challenge") public String challenge(Principal principal,HttpSession session,@RequestParam String code,RedirectAttributes flash) {
        long actor=access.id(principal);
        try {
            check(actor);
            factors.challenge(actor,(UUID)session.getAttribute(SecurityConfig.LOGIN_KEY),code);
            boolean admin = !"CLIENT".equals(access.user(principal).get("role"));
            return "redirect:" + LoginDestination.consume(session, admin);
        } catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); return "redirect:/account/mfa"; }
    }
    private void check(long actor) {
        if(!limits.allow("mfa:"+actor,12,300)) throw new IllegalArgumentException("Wait five minutes before trying again.");
    }
}

