package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.service.GuestIntakeService;
import com.assignment.chamnongdai.service.OnlinePaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Guest side of online payment. The guest can only start a payment for their own waiting declaration
 * (token + reference) and can only read a server-verified status; nothing here can mark a payment paid.
 */
@Controller
public class GuestPaymentController {
    private final GuestIntakeService intake;
    private final OnlinePaymentService payments;
    private final String publicOrigin;

    public GuestPaymentController(GuestIntakeService intake, OnlinePaymentService payments,
                                  @Value("${APP_PUBLIC_ORIGIN:}") String publicOrigin) {
        this.intake = intake;
        this.payments = payments;
        this.publicOrigin = publicOrigin;
    }

    private static void privateHeaders(HttpServletResponse response) {
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Robots-Tag", "noindex, nofollow");
    }

    private String origin(HttpServletRequest request) {
        if (publicOrigin.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")) return publicOrigin;
        return ServletUriComponentsBuilder.fromContextPath(request).build().toUriString();
    }

    @PostMapping("/give/{token}/pay")
    public String start(@PathVariable String token, @RequestParam(defaultValue = "") String ref,
                        @RequestParam(defaultValue = "") String provider, HttpServletRequest request,
                        HttpServletResponse response, RedirectAttributes flash) {
        privateHeaders(response);
        try {
            long event = intake.eventOf(token);
            var declaration = intake.declarationOf(token, ref, request.getRemoteAddr());
            String origin = origin(request);
            var created = payments.start(event, declaration, com.assignment.chamnongdai.service.Rules.choice(provider, "ABA", "ACLEDA"),
                    origin + "/give/" + token + "/pay", origin + "/payments/callback/" + provider);
            return "redirect:/give/" + token + "/pay/" + created.get("reference");
        } catch (IllegalArgumentException failure) {
            flash.addFlashAttribute("error", failure.getMessage());
            flash.addFlashAttribute("reference", ref.matches("[A-Fa-f0-9]{8}") ? ref.toUpperCase() : "");
            return "redirect:/give/" + token;
        }
    }

    @GetMapping("/give/{token}/pay/{payment}")
    public String status(@PathVariable String token, @PathVariable String payment, Model model, HttpServletResponse response) {
        privateHeaders(response);
        model.addAttribute("token", token);
        model.addAttribute("payment", payment);
        try {
            long event = intake.eventOf(token);
            var view = payments.guestView(event, payment);
            if ("PROCESSING".equals(view.get("status"))) {
                try { payments.refresh(payment); } catch (RuntimeException bankUnavailable) { /* keep showing the last verified status */ }
                view = payments.guestView(event, payment);
            }
            model.addAttribute("pay", view);
        } catch (IllegalArgumentException unavailable) {
            model.addAttribute("unavailable", true);
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        }
        return "public/give-pay";
    }
}
