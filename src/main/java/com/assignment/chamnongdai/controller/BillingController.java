package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.BillingService;
import com.assignment.chamnongdai.service.PlatformService;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class BillingController {
    private final Access access;
    private final BillingService billing;
    private final PlatformService platform;
    private final com.assignment.chamnongdai.service.ReportPdf pdf;
    public BillingController(Access access,BillingService billing,PlatformService platform,com.assignment.chamnongdai.service.ReportPdf pdf) {
        this.access=access;this.billing=billing;this.platform=platform;this.pdf=pdf;
    }
    @GetMapping("/workspaces/{space}/billing")
    public String billing(@PathVariable long space,Principal p,Model model) {
        long user=access.id(p);
        model.addAttribute("space",billing.owner(space,user,false));model.addAttribute("sub",billing.current(space,user));
        model.addAttribute("plans",platform.publicPlans());model.addAttribute("invoices",billing.invoices(space,user));
        model.addAttribute("availableFeatures",billing.availableFeatures(space,user));
        model.addAttribute("manual",billing.manual());return "workspace/billing";
    }
    @GetMapping("/workspaces/{space}/billing/preview")
    public String preview(@PathVariable long space,@RequestParam long plan,@RequestParam(defaultValue="") String promotion,Principal p,Model m) {
        m.addAttribute("quote",billing.quote(space,access.id(p),plan,promotion));m.addAttribute("spaceId",space);
        m.addAttribute("term",billing.paidTerm(space,access.id(p)));
        m.addAttribute("manual",billing.manual());m.addAttribute("requestKey",UUID.randomUUID());return "workspace/quote";
    }
    @PostMapping("/workspaces/{space}/billing/subscribe")
    public String subscribe(@PathVariable long space,@RequestParam long plan,@RequestParam(defaultValue="") String promotion,
            @RequestParam UUID requestKey,@RequestParam BigDecimal total,@RequestParam(defaultValue="false") boolean consent,Principal p) {
        long id=billing.checkout(space,access.id(p),plan,promotion,requestKey,total,consent);
        return "redirect:/workspaces/"+space+"/billing/invoices/"+id;
    }
    @PostMapping("/workspaces/{space}/billing/trial")
    public String trial(@PathVariable long space,@RequestParam long plan,@RequestParam UUID requestKey,@RequestParam(defaultValue="false") boolean consent,Principal p) {
        return "redirect:/workspaces/"+space+"/billing/invoices/"+billing.trial(space,access.id(p),plan,requestKey,consent);
    }
    @PostMapping("/workspaces/{space}/billing/schedule")
    public String schedule(@PathVariable long space,@RequestParam long plan,@RequestParam(defaultValue="") String promotion,
            @RequestParam UUID requestKey,@RequestParam BigDecimal total,@RequestParam(defaultValue="false") boolean consent,
            @RequestParam long preceding,@RequestParam java.time.Instant effective,Principal p) {
        long id=billing.schedule(space,access.id(p),plan,promotion,requestKey,total,consent,preceding,effective);
        return "redirect:/workspaces/"+space+"/billing/invoices/"+id;
    }
    @PostMapping("/workspaces/{space}/billing/scheduled/{id}/withdraw")
    public String withdraw(@PathVariable long space,@PathVariable long id,Principal p) {
        billing.withdraw(space,access.id(p),id);return "redirect:/workspaces/"+space+"/billing";
    }
    @GetMapping("/workspaces/{space}/billing/invoices/{id}")
    public String invoice(@PathVariable long space,@PathVariable long id,Principal p,Model m) {
        m.addAttribute("pdf",pdf.available());m.addAttribute("invoice",billing.invoice(space,access.id(p),id));return "workspace/invoice";
    }
    @GetMapping("/workspaces/{space}/billing/invoices/{id}/pdf")
    public org.springframework.http.ResponseEntity<byte[]> pdf(@PathVariable long space,@PathVariable long id,Principal p) throws java.io.IOException {
        byte[] body=pdf.invoice(billing.invoice(space,access.id(p),id));
        billing.invoiceDownloaded(space,access.id(p),id);
        return org.springframework.http.ResponseEntity.ok().contentType(org.springframework.http.MediaType.APPLICATION_PDF)
            .header("Content-Disposition","attachment; filename=invoice-"+id+".pdf").cacheControl(org.springframework.http.CacheControl.noStore()).body(body);
    }
    @PostMapping("/workspaces/{space}/billing/cancel")
    public String cancel(@PathVariable long space,Principal p,@RequestParam(defaultValue="false") boolean confirm) {
        if(!confirm) throw new IllegalArgumentException("Confirm cancellation.");
        billing.cancel(space,access.id(p));return "redirect:/workspaces/"+space+"/billing";
    }
    @GetMapping("/admin/billing")
    public String control(Principal p,Model m) {
        m.addAllAttributes(billing.adminPage(access.id(p)));m.addAttribute("plans",platform.publicPlans());
        m.addAttribute("manual",billing.manual());return "admin/billing";
    }
    @PostMapping("/admin/billing/{invoice}/verify")
    public String verify(@PathVariable long invoice,@RequestParam String reference,@RequestParam String amount,@RequestParam String currency,
        @RequestParam(defaultValue="false") boolean confirmed,Principal p) {
        billing.verify(access.id(p),invoice,reference,amount,currency,confirmed);return "redirect:/admin/billing";
    }
    @PostMapping("/admin/billing/refunds")
    public String refund(@RequestParam long invoice,@RequestParam String reference,@RequestParam String currency,
                         @RequestParam String amount,@RequestParam(defaultValue="false") boolean confirmed,Principal principal) {
        billing.recordRefund(access.id(principal),invoice,reference,currency,amount,confirmed);
        return "redirect:/admin/billing";
    }
    @PostMapping("/admin/billing/promotions")
    public String promotion(@RequestParam String code,@RequestParam long plan,@RequestParam int discount,@RequestParam LocalDate expires,
                            @RequestParam int limit,Principal p) {
        billing.promotion(access.id(p),code,plan,discount,expires,limit);return "redirect:/admin/billing";
    }
}



