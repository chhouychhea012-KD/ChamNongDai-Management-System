package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.ChamnongdaiDashboardService;
import com.assignment.chamnongdai.service.ChamnongdaiDashboardService.Filter;
import com.assignment.chamnongdai.service.GiftFilter;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.FinanceService;
import com.assignment.chamnongdai.service.GuestIntakeService;
import com.assignment.chamnongdai.service.InvitationQr;
import com.assignment.chamnongdai.service.Rules;
import com.assignment.chamnongdai.service.WeddingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.security.Principal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Owner Chamnongdai dashboard: every gift (guest QR and team entries) plus guest records awaiting review. */
@Controller
@RequestMapping("/events/{event}/chamnongdai")
public class ChamnongdaiController {
    private static final int PAGE_SIZE = 25;
    private final ChamnongdaiDashboardService dashboard;
    private final GuestIntakeService intake;
    private final Access access;
    private final EventPageContext pages;
    private final Store db;
    private final WeddingService weddings;
    private final FinanceService finance;
    private final String publicOrigin;

    public ChamnongdaiController(ChamnongdaiDashboardService dashboard, GuestIntakeService intake, Access access,
                                 EventPageContext pages, Store db, WeddingService weddings, FinanceService finance,
                                 @Value("${APP_PUBLIC_ORIGIN:}") String publicOrigin) {
        this.dashboard = dashboard;
        this.intake = intake;
        this.access = access;
        this.pages = pages;
        this.db = db;
        this.weddings = weddings;
        this.finance = finance;
        this.publicOrigin = publicOrigin;
    }

    @GetMapping
    public String page(@PathVariable long event, @RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "ALL") String kind, @RequestParam(defaultValue = "ALL") String source,
                       @RequestParam(defaultValue = "ALL") String status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate through,
                       @RequestParam(defaultValue = "1") int page, Principal principal, Model model, HttpServletRequest request) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER", "MANAGER", "FINANCE");
        pages.populate(event, actor, model);
        Filter filter;
        try {
            filter = new Filter(q, kind, source, status, from, through);
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
            filter = Filter.all();
        }
        int current = Math.max(1, Math.min(page, 100000));
        var rows = dashboard.records(event, actor, filter, PAGE_SIZE + 1, (long) (current - 1) * PAGE_SIZE);
        model.addAttribute("summary", dashboard.summary(event, actor));
        model.addAttribute("filter", filter);
        model.addAttribute("records", rows.stream().limit(PAGE_SIZE).toList());
        model.addAttribute("hasNext", rows.size() > PAGE_SIZE);
        model.addAttribute("page", current);
        model.addAttribute("waiting", intake.declarations(event, actor, "PENDING").stream().limit(20).toList());
        model.addAttribute("kinds", ChamnongdaiDashboardService.KINDS);
        model.addAttribute("sources", ChamnongdaiDashboardService.SOURCES);
        model.addAttribute("states", GiftFilter.STATES);
        if (!model.containsAttribute("requestKey")) model.addAttribute("requestKey", UUID.randomUUID());
        if ("OWNER".equals(model.getAttribute("eventRole"))) {
            model.addAttribute("link", intake.active(event, actor));
            String saved = intake.activeToken(event, actor);
            String origin = publicOrigin.matches("(https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?|http://(192\\.168|10\\.[0-9]{1,3}|172\\.(1[6-9]|2[0-9]|3[01]))\\.[0-9]{1,3}\\.[0-9]{1,3}:[0-9]{1,5})") ? publicOrigin
                    : ServletUriComponentsBuilder.fromContextPath(request).build().toUriString();
            if (saved != null) {
                String link = origin + "/give/" + saved;
                model.addAttribute("newLink", link);
                model.addAttribute("qrImage", InvitationQr.image(link));
                model.addAttribute("qrReshown", true);
                model.addAttribute("insecureOrigin", !origin.startsWith("https://"));
            }
        }
        return "event/chamnongdai";
    }

    @PostMapping("/declarations/{id}/reject")
    public String reject(@PathVariable long event, @PathVariable UUID id, @RequestParam(defaultValue = "") String note,
                         Principal principal, RedirectAttributes flash) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER", "MANAGER");
        try {
            intake.reject(event, actor, id, note);
            flash.addFlashAttribute("success", "Guest record marked as not accepted.");
        } catch (IllegalArgumentException failure) {
            flash.addFlashAttribute("error", failure.getMessage());
        }
        return "redirect:/events/" + event + "/chamnongdai";
    }

    /** One-form cash entry on the Chamnongdai page. Uses the same gift rules as the full record form. */
    @PostMapping("/quick")
    public String quick(@PathVariable long event, @RequestParam String key, @RequestParam(defaultValue = "") String name,
                        @RequestParam(defaultValue = "SHARED") String side, @RequestParam(defaultValue = "") String kind,
                        @RequestParam(defaultValue = "USD") String currency, @RequestParam(defaultValue = "") String amount,
                        @RequestParam(defaultValue = "") String note, Principal principal, RedirectAttributes flash) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER", "MANAGER", "CASHIER");
        try {
            String guestName = java.text.Normalizer.normalize(Rules.text(name, 160), java.text.Normalizer.Form.NFC);
            Rules.choice(kind, "NEW", "RETURN");
            Rules.choice(currency, "USD", "KHR");
            Rules.choice(side, "BRIDE", "GROOM", "SHARED");
            var found = db.rows("SELECT id FROM guest WHERE event_id=? AND NOT archived AND lower(name)=lower(?) ORDER BY id LIMIT 2",
                    event, guestName);
            if (found.size() > 1) throw new IllegalArgumentException("Several guests have this name. Use the full record form.");
            long guest = found.isEmpty() ? weddings.walkInGiver(event, actor, guestName, side)
                    : ((Number) found.getFirst().get("id")).longValue();
            String cleanAmount = Rules.money(amount, currency, true).toPlainString();
            boolean usd = "USD".equals(currency);
            long gift = finance.record(event, actor, guest, key, usd ? cleanAmount : "0", usd ? "0" : cleanAmount,
                    "0", "0", "BANK", "", "", "", Rules.optional(note, 240));
            intake.afterRecord(event, actor, gift, kind, null);
            flash.addFlashAttribute("success", "Gift saved");
        } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException failure) {
            flash.addFlashAttribute("error", failure instanceof IllegalArgumentException
                    ? failure.getMessage() : "Duplicate payment reference or conflicting record");
            flash.addFlashAttribute("quick", java.util.Map.of("name", name, "side", side, "kind", kind,
                    "currency", currency, "amount", amount, "note", note));
            flash.addFlashAttribute("requestKey", key);
        }
        return "redirect:/events/" + event + "/chamnongdai#quick";
    }
}
