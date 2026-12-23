package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.FinanceService;
import com.assignment.chamnongdai.service.SettingsGovernance;
import com.assignment.chamnongdai.service.WeddingService;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/events/{event}")
public class GiftCaptureController {
    private final Store db;
    private final Access access;
    private final EventPageContext pages;
    private final WeddingService weddings;
    private final FinanceService finance;
    private final com.assignment.chamnongdai.service.GuestIntakeService intake;

    public GiftCaptureController(Store db, Access access, EventPageContext pages,
                                 WeddingService weddings, FinanceService finance,
                                 com.assignment.chamnongdai.service.GuestIntakeService intake) {
        this.db = db;
        this.access = access;
        this.pages = pages;
        this.weddings = weddings;
        this.finance = finance;
        this.intake = intake;
    }

    @GetMapping("/record")
    public String form(@PathVariable long event, @RequestParam(defaultValue="") String q,
                       @RequestParam(required=false) Long guest,
                       @RequestParam(required=false) String declaration, Principal principal, Model model) {
        long actor = access.id(principal);
        access.require(event, actor, "OWNER", "MANAGER", "CASHIER");
        if (q.length() > 160 || (guest != null && guest <= 0)) {
            throw new IllegalArgumentException("Invalid guest search");
        }
        pages.populate(event, actor, model);
        long selected = guest == null ? 0 : guest;
        String declarationId = declaration != null ? declaration : (String) model.asMap().get("declarationId");
        if (declarationId != null && !declarationId.isBlank()) {
            try {
                var declared = intake.pendingDeclaration(event, actor, UUID.fromString(declarationId.trim()));
                model.addAttribute("declared", declared);
                model.addAttribute("declarationId", declarationId.trim());
                if (q.isBlank()) q = (String) declared.get("guest_name");
            } catch (IllegalArgumentException invalid) {
                model.addAttribute("error", invalid.getMessage());
            }
        }
        model.addAttribute("q", q);
        model.addAttribute("itemCategories",db.rows("SELECT id,name,khmer_name FROM event_item_category WHERE event_id=? AND active ORDER BY name,id",event));
        model.addAttribute("guests", db.rows("""
                SELECT id, name, side FROM guest WHERE event_id=? AND NOT archived
                  AND (lower(name) LIKE lower(?) OR id=?)
                ORDER BY CASE WHEN id=? THEN 0 ELSE 1 END, name, id LIMIT 250
                """, event, "%" + q + "%", selected, selected));
        model.addAttribute("receivingAccounts", db.rows("""
                SELECT id, bank_name, account_suffix, currency FROM receiving_account
                WHERE event_id=? AND active AND verified_by IS NOT NULL ORDER BY bank_name,id
                """, event));
        var stations = db.rows("""
                SELECT st.* FROM station st JOIN cashier_shift sh ON sh.station_id=st.id
                WHERE sh.event_id=? AND sh.user_id=? AND sh.status='OPEN'
                """, event, actor);
        var offered=SettingsGovernance.paymentMethods(db,event);
        var stationMethods=new java.util.HashMap<String,Boolean>();
        for(String method:List.of("CASH","BANK","QR")){
            String flag=method.toLowerCase(java.util.Locale.ROOT)+"_allowed";
            stationMethods.put(flag,offered.contains(method)&&(stations.isEmpty()||Boolean.TRUE.equals(stations.getFirst().get(flag))));
        }
        model.addAttribute("captureStation",stationMethods);
        model.addAttribute("selectedGuest", guest);
        if (!model.containsAttribute("requestKey")) model.addAttribute("requestKey", UUID.randomUUID());
        if (!model.containsAttribute("input")) model.addAttribute("input", Map.of());
        if (!model.containsAttribute("extraInput")) model.addAttribute("extraInput", List.of());
        return "event/record";
    }

    @PostMapping("/record/guest")
    public String walkInGiver(@PathVariable long event, @RequestParam String name, @RequestParam String side,
                              Principal principal, RedirectAttributes flash) {
        try {
            long guest = weddings.walkInGiver(event, access.id(principal), name, side);
            return "redirect:/events/" + event + "/record?guest=" + guest;
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
            flash.addFlashAttribute("walkInName", name);
            flash.addFlashAttribute("walkInSide", side);
            flash.addAttribute("q", name);
            return "redirect:/events/" + event + "/record";
        }
    }

    @PostMapping("/record")
    public org.springframework.web.servlet.view.RedirectView save(@PathVariable long event, @RequestParam long guest, @RequestParam String key,
                       @RequestParam(defaultValue="0") String cashUsd, @RequestParam(defaultValue="0") String cashKhr,
                       @RequestParam(defaultValue="0") String digitalUsd, @RequestParam(defaultValue="0") String digitalKhr,
                       @RequestParam(defaultValue="BANK") String method, @RequestParam(defaultValue="") String refUsd,
                       @RequestParam(defaultValue="") String refKhr, @RequestParam(defaultValue="") String item,
                       @RequestParam(defaultValue="") String note, @RequestParam(required=false) Long usdAccount,
                       @RequestParam(required=false) Long khrAccount, @RequestParam(defaultValue="false") boolean another,
                       @RequestParam(required=false) String giverKind, @RequestParam(required=false) String declaration,
                       @RequestParam MultiValueMap<String,String> fields, Principal principal, RedirectAttributes flash) {
        List<DigitalLineForm> extra = List.of();
        long actor = access.id(principal);
        access.require(event, actor, "OWNER", "MANAGER", "CASHIER");
        try {
            extra = DigitalLineForm.read(fields);
            long gift = finance.record(event, actor, guest, key, cashUsd, cashKhr, digitalUsd, digitalKhr,
                    method, refUsd, refKhr, item, note, usdAccount, khrAccount,
                    extra.stream().map(DigitalLineForm::payment).toList(),
                    optionalCategory(fields.getFirst("itemCategory")),itemQuantity(fields.getFirst("itemQuantity")),
                    com.assignment.chamnongdai.service.Rules.optional(fields.getFirst("itemUnit"),8));
            intake.afterRecord(event, actor, gift, giverKind, declaration);
            flash.addFlashAttribute("success", "Gift saved");
            if (another) {
                flash.addFlashAttribute("lastGift", gift);
                return captureRedirect("/events/" + event + "/record");
            }
            return captureRedirect("/events/" + event + "/gifts/" + gift);
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        } catch (DataIntegrityViolationException error) {
            flash.addFlashAttribute("error", "Duplicate payment reference or conflicting record");
        }
        flash.addFlashAttribute("extraInput", extra);
        flash.addFlashAttribute("itemCategory",fields.getFirst("itemCategory"));
        flash.addFlashAttribute("itemQuantity",fields.getFirst("itemQuantity"));
        flash.addFlashAttribute("itemUnit",fields.getFirst("itemUnit"));
        flash.addFlashAttribute("requestKey", key);
        flash.addFlashAttribute("declarationId", declaration);
        flash.addFlashAttribute("giverKind", giverKind);
        flash.addFlashAttribute("usdAccount", usdAccount);
        flash.addFlashAttribute("khrAccount", khrAccount);
        flash.addFlashAttribute("input", Map.of("cashUsd", cashUsd, "cashKhr", cashKhr,
                "digitalUsd", digitalUsd, "digitalKhr", digitalKhr, "method", method, "refUsd", refUsd,
                "refKhr", refKhr, "item", item, "note", note));
        return captureRedirect("/events/" + event + "/record?guest=" + guest);
    }

    private static org.springframework.web.servlet.view.RedirectView captureRedirect(String path) {
        return new org.springframework.web.servlet.view.RedirectView(path,true) {
            @Override protected void sendRedirect(jakarta.servlet.http.HttpServletRequest request,
                    jakarta.servlet.http.HttpServletResponse response,String target,boolean http10Compatible) throws java.io.IOException {
                if ("1".equals(request.getHeader("X-Capture-Navigation"))) {
                    response.setStatus(204);
                    response.setHeader("X-Capture-Location",target);
                    response.setHeader("Cache-Control","no-store");
                } else super.sendRedirect(request,response,target,http10Compatible);
            }
        };
    }
    private static Long optionalCategory(String raw) {
        if(raw==null || raw.isBlank()) return null;
        try {return Long.valueOf(raw);} catch(NumberFormatException ex){throw new IllegalArgumentException("Invalid selection");}
    }
    private static int itemQuantity(String raw) {
        if(raw==null || raw.isBlank()) return 1;
        try {return Integer.parseInt(raw);} catch(NumberFormatException ex){throw new IllegalArgumentException("Enter an item description and a quantity from 1 to 10000.");}
    }
}
