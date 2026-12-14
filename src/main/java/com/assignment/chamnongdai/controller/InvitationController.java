package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.service.InvitationService;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/invite/{token}")
public class InvitationController {
    private final InvitationService invitations;
    public InvitationController(InvitationService invitations) {this.invitations=invitations;}

    @PostMapping("/language")
    public String language(@PathVariable String token,@RequestParam String locale,jakarta.servlet.http.HttpServletRequest request,HttpServletResponse response) {
        invitations.visit(token);
        com.assignment.chamnongdai.service.Rules.choice(locale,"en","km");
        var resolver=org.springframework.web.servlet.support.RequestContextUtils.getLocaleResolver(request);
        if(resolver!=null) resolver.setLocale(request,response,java.util.Locale.forLanguageTag(locale));
        return "redirect:/invite/"+token;
    }

    @GetMapping
    public String open(@PathVariable String token,Model model,HttpServletResponse response) {
        response.setHeader("Referrer-Policy","no-referrer");
        response.setHeader("Cache-Control","no-store");
        response.setHeader("X-Robots-Tag","noindex, nofollow");
        var data=invitations.visit(token);
        model.addAttribute("gallery",invitations.gallery(token));
        model.addAttribute("bankInstructions",invitations.bankInstructions(token));
        model.addAttribute("daysUntil",java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(ZoneId.of("Asia/Phnom_Penh")),((java.sql.Date)data.get("scheduled")).toLocalDate()));
        model.addAttribute("token",token);
        model.addAttribute("checkinQr",com.assignment.chamnongdai.service.InvitationQr.image(InvitationService.checkinCode(token)));
        model.addAttribute("invitation",data);
        model.addAttribute("accepting",!LocalDate.now(ZoneId.of("Asia/Phnom_Penh")).isAfter(((java.sql.Date)data.get("deadline")).toLocalDate()));
        return "public/invitation";
    }
    @GetMapping("/media/{image}")
    public org.springframework.http.ResponseEntity<byte[]> media(@PathVariable String token,@PathVariable java.util.UUID image) {
        var photo=invitations.photo(token,image);
        return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .header("Referrer-Policy","no-referrer").header("X-Robots-Tag","noindex, nofollow").header("X-Content-Type-Options","nosniff")
                .contentType(org.springframework.http.MediaType.parseMediaType((String)photo.get("media_type"))).body((byte[])photo.get("content"));
    }
    @PostMapping("/received")
    public String acknowledge(@PathVariable String token,HttpServletResponse response) {
        response.setHeader("Referrer-Policy","no-referrer");
        invitations.acknowledge(token);return "redirect:/invite/"+token;
    }
    @PostMapping("/unsubscribe")
    public String unsubscribe(@PathVariable String token,RedirectAttributes flash,HttpServletResponse response) {
        response.setHeader("Referrer-Policy","no-referrer");
        invitations.unsubscribe(token);
        flash.addFlashAttribute("success","Invitation emails have been turned off.");
        return "redirect:/invite/"+token;
    }
    @PostMapping("/rsvp")
    public String respond(@PathVariable String token,@ModelAttribute InvitationService.ResponseForm form,RedirectAttributes flash,HttpServletResponse response) {
        response.setHeader("Referrer-Policy","no-referrer");
        try {invitations.respond(token,form);flash.addFlashAttribute("success","Your response has been saved. Thank you.");}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        return "redirect:/invite/"+token;
    }
}

