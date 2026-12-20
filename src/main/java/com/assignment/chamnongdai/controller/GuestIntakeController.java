package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.GuestIntakeService;
import com.assignment.chamnongdai.service.InvitationQr;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Guest QR recording: public declaration page (/give/{token}) and owner QR management (/events/{event}/qr). */
@Controller
public class GuestIntakeController {
    private final GuestIntakeService intake;
    private final Access access;
    private final EventPageContext pages;
    private final String publicOrigin;
    private final com.assignment.chamnongdai.service.OnlinePaymentService payments;

    public GuestIntakeController(GuestIntakeService intake, Access access, EventPageContext pages,
                                 @Value("${APP_PUBLIC_ORIGIN:}") String publicOrigin,
                                 com.assignment.chamnongdai.service.OnlinePaymentService payments) {
        this.payments = payments;
        this.intake = intake;
        this.access = access;
        this.pages = pages;
        this.publicOrigin = publicOrigin;
    }

    // ---- Public guest page ------------------------------------------------------------------

    private static void privateHeaders(HttpServletResponse response) {
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Robots-Tag", "noindex, nofollow");
    }

    @GetMapping("/give/{token}")
    public String open(@PathVariable String token, Model model, HttpServletResponse response) {
        privateHeaders(response);
        model.addAttribute("token", token);
        try {
            model.addAttribute("eventInfo", intake.open(token));
        } catch (IllegalArgumentException unavailable) {
            model.addAttribute("unavailable", true);
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return "public/give";
        }
        if (model.containsAttribute("reference")) {
            try { model.addAttribute("offered", payments.offered(intake.eventOf(token))); }
            catch (RuntimeException none) { model.addAttribute("offered", java.util.List.of()); }
        }
        if (!model.containsAttribute("requestKey")) model.addAttribute("requestKey", UUID.randomUUID());
        if (!model.containsAttribute("giveForm")) model.addAttribute("giveForm", Map.of());
        return "public/give";
    }

    @PostMapping("/give/{token}")
    public String submit(@PathVariable String token, @RequestParam(defaultValue = "") String requestKey,
                         @RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String kind,
                         @RequestParam(defaultValue = "") String currency, @RequestParam(defaultValue = "") String amount,
                         @RequestParam(defaultValue = "") String phone, @RequestParam(defaultValue = "") String message,
                         HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        privateHeaders(response);
        try {
            String reference = intake.submit(token, new GuestIntakeService.Form(requestKey, name, kind, currency,
                    amount, phone, message), request.getRemoteAddr());
            flash.addFlashAttribute("reference", reference);
        } catch (IllegalArgumentException failure) {
            flash.addFlashAttribute("error", failure.getMessage());
            flash.addFlashAttribute("requestKey", keyOrNew(requestKey));
            flash.addFlashAttribute("giveForm", Map.of("name", name, "kind", kind, "currency", currency,
                    "amount", amount, "phone", phone, "message", message));
        }
        return "redirect:/give/" + token;
    }

    @PostMapping("/give/{token}/language")
    public String language(@PathVariable String token, @RequestParam String locale, HttpServletRequest request,
                           HttpServletResponse response) {
        com.assignment.chamnongdai.service.Rules.choice(locale, "en", "km");
        var resolver = RequestContextUtils.getLocaleResolver(request);
        if (resolver != null) resolver.setLocale(request, response, java.util.Locale.forLanguageTag(locale));
        return "redirect:/give/" + token;
    }

    private static UUID keyOrNew(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException invalid) {
            return UUID.randomUUID();
        }
    }

    // ---- Owner QR management ------------------------------------------------------------------

    @GetMapping("/events/{event}/qr")
    public String page(@PathVariable long event, Principal principal, Model model, HttpServletRequest request,
                       HttpServletResponse response) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER");
        response.setHeader("Cache-Control", "no-store");
        return owner(event, actor, model, origin(request));
    }

    @PostMapping("/events/{event}/qr/issue")
    public String issue(@PathVariable long event, Principal principal, Model model, HttpServletRequest request,
                        HttpServletResponse response) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        String origin = origin(request);
        try {
            String link = origin + "/give/" + intake.issue(event, actor);
            if (intake.activeToken(event, actor) != null) return "redirect:/events/" + event + "/chamnongdai#qr";
            model.addAttribute("newLink", link);
            model.addAttribute("qrImage", InvitationQr.image(link));
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return owner(event, actor, model, origin);
    }

    @PostMapping("/events/{event}/qr/revoke")
    public String revoke(@PathVariable long event, Principal principal, RedirectAttributes flash) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER");
        try {
            intake.revoke(event, actor);
        } catch (IllegalArgumentException failure) {
            flash.addFlashAttribute("error", failure.getMessage());
        }
        return "redirect:/events/" + event + "/chamnongdai#qr";
    }

    private String owner(long event, long actor, Model model, String origin) {
        pages.populate(event, actor, model);
        var records = intake.declarations(event, actor, null);
        model.addAttribute("declarations", records.stream().limit(10).toList());
        model.addAttribute("qrCount", records.size());
        model.addAttribute("link", intake.active(event, actor));
        if (origin != null && model.getAttribute("newLink") == null) {
            String saved = intake.activeToken(event, actor);
            if (saved != null) {
                String link = origin + "/give/" + saved;
                model.addAttribute("newLink", link);
                model.addAttribute("qrImage", InvitationQr.image(link));
                model.addAttribute("qrReshown", true);
            }
        }
        model.addAttribute("insecureOrigin", origin != null && !origin.startsWith("https://") && model.getAttribute("newLink") != null);
        return "event/qr";
    }

    private String origin(HttpServletRequest request) {
        if (publicOrigin.matches("(https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?|http://(192\\.168|10\\.[0-9]{1,3}|172\\.(1[6-9]|2[0-9]|3[01]))\\.[0-9]{1,3}\\.[0-9]{1,3}:[0-9]{1,5})")) return publicOrigin;
        return ServletUriComponentsBuilder.fromContextPath(request).build().toUriString();
    }
}
