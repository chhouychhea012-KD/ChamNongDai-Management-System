package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.OnlinePaymentService;
import com.assignment.chamnongdai.service.RequestLimits;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Online payments: the bank callback (public, authenticated by the provider adapter, CSRF-exempt for this one
 * route) and the owner's merchant configuration page.
 */
@Controller
public class PaymentController {
    private static final Logger LOG = LoggerFactory.getLogger(PaymentController.class);
    private final OnlinePaymentService payments;
    private final Access access;
    private final RequestLimits limits;
    private final EventPageContext pages;

    public PaymentController(OnlinePaymentService payments, Access access, RequestLimits limits, EventPageContext pages) {
        this.payments = payments;
        this.access = access;
        this.limits = limits;
        this.pages = pages;
    }

    /** Bank-to-server notification. Nothing from the browser is trusted; the response never explains failures. */
    @PostMapping("/payments/callback/{provider}")
    public ResponseEntity<String> callback(@PathVariable String provider, @RequestBody(required = false) byte[] raw,
                                           HttpServletRequest request) {
        if (!limits.allow("pay-callback:" + request.getRemoteAddr(), 120, 60)) return ResponseEntity.status(429).body("");
        var headers = new HashMap<String, String>();
        request.getHeaderNames().asIterator().forEachRemaining(n -> headers.put(n.toLowerCase(), request.getHeader(n)));
        var body = raw == null ? "" : new String(raw, StandardCharsets.UTF_8);
        try {
            payments.callback(provider.toUpperCase(), headers, body);
            return ResponseEntity.ok("OK");
        } catch (RuntimeException e) {
            LOG.warn("Payment callback rejected for provider {}", provider.replaceAll("[^A-Za-z]", ""));
            return ResponseEntity.badRequest().body("");
        }
    }

    @GetMapping("/events/{event}/online-payments")
    public String owner(@PathVariable long event, Principal principal, Model model) {
        long actor = access.id(principal);
        pages.populate(event, actor, model);
        model.addAttribute("configs", payments.configs(event, actor));
        model.addAttribute("canStoreSecrets", payments.canStoreSecrets());
        model.addAttribute("summary", payments.summary(event, actor));
        model.addAttribute("recent", payments.recent(event, actor));
        return "event/payments";
    }

    @PostMapping("/events/{event}/online-payments/{provider}")
    public String save(@PathVariable long event, @PathVariable String provider, @RequestParam(defaultValue = "") String merchantId,
                       @RequestParam(defaultValue = "") String secret, @RequestParam(defaultValue = "false") boolean enabled,
                       Principal principal, RedirectAttributes redirect) {
        try {
            payments.saveConfig(event, access.id(principal), provider.toUpperCase(), merchantId, secret, enabled);
            redirect.addFlashAttribute("success", "Payment settings saved");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/events/" + event + "/online-payments";
    }
}
