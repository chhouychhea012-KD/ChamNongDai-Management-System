package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.IdentityService;
import com.assignment.chamnongdai.service.PlatformService;
import com.assignment.chamnongdai.service.RequestLimits;
import com.assignment.chamnongdai.service.Rules;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PublicController {
    private final PlatformService platform;
    private final IdentityService identity;
    private final RequestLimits limits;
    private final SessionLocaleResolver locales;
    private final Store db;
    public PublicController(PlatformService platform,IdentityService identity,RequestLimits limits,SessionLocaleResolver locales,Store db) {
        this.platform=platform; this.identity=identity; this.limits=limits; this.locales=locales; this.db=db;
    }
    private static String lang(Locale locale) { return locale.getLanguage().equals("km")?"km":"en"; }
    @GetMapping("/") public String home(Model model,Locale locale) {
        model.addAttribute("publicLanding", true);
        model.addAttribute("notice",platform.published("notice",lang(locale)));
        return "public/home";
    }
    @GetMapping({"/about","/privacy-policy","/terms","/help","/features","/faq"})
    public String page(HttpServletRequest request,Locale locale,@RequestParam(defaultValue="") String q,Model model) {
        String page=request.getServletPath().substring(1);
        model.addAttribute("page",page);
        var document=platform.published(page,lang(locale));
        model.addAttribute("document",document);
        if ("about".equals(page)) return "public/about";
        model.addAttribute("q",q);
        String query=q.strip().toLowerCase(Locale.ROOT);
        boolean km=lang(locale).equals("km");
        var help= km ? List.of(
            new String[]{"តើខ្ញុំត្រៀមកម្មវិធីដូចម្តេច?","បង្កើតកម្មវិធី រួចកំណត់អត្រាប្តូរប្រាក់ បន្ថែមភ្ញៀវ និងចាត់តាំងក្រុមការងារ។"},
            new String[]{"តើធ្វើដូចម្តេចដើម្បីកត់ចំណងដៃ?","បើកវេនសម្រាប់សាច់ប្រាក់។ ការទូទាត់ឌីជីថលត្រូវផ្ទៀងផ្ទាត់ជាមួយធនាគារ។"},
            new String[]{"តើធ្វើដូចម្តេចដើម្បីបិទវេន?","រាប់ប្រាក់ដុល្លារ និងប្រាក់រៀលដាច់ដោយឡែក ហើយផ្ញើឱ្យអ្នកត្រួតពិនិត្យ។"},
            new String[]{"តើអាចមើលកំណត់ត្រាចាស់បានទេ?","អ្នកមានសិទ្ធិអាចបើកសៀវភៅចំណងដៃនិងរបាយការណ៍ដែលបានទុកក្នុងបណ្ណសារ។"}
        ) : List.of(
            new String[]{"How do I prepare a ceremony?","Create an event, confirm the accounting rate, add guests and assign the reception, cashier and finance team."},
            new String[]{"How do I record a gift?","Open a cashier shift for cash. Add each original currency separately. A finance reviewer confirms digital transfers against bank records."},
            new String[]{"How do I reconcile cash?","Count USD and KHR independently at shift close. Submit a reason for differences and ask an independent reviewer to check the count."},
            new String[]{"Can I look up past gifts?","Open the archived event and choose Gift book or Reports. Your event membership determines which records you can read."}
        );
        model.addAttribute("topics",help.stream().filter(t -> (t[0]+" "+t[1]).toLowerCase(Locale.ROOT).contains(query)).toList());
        return "public/page";
    }
    @GetMapping("/pricing") public String pricing(Model model,Locale locale) {
        var plans=platform.publicPlans();
        boolean fallback=plans.isEmpty();
        if (fallback) {
            boolean khmer="km".equals(locale.getLanguage());
            plans=List.of(
                plan("FREE",BigDecimal.ZERO,"USD","EVENT",khmer?"សម្រាប់ការរៀបចំមូលដ្ឋាន និងពិធីតូចៗ។":"For a simple ceremony and a clear guest list.",1,100,3,2),
                plan("PERSONAL",new BigDecimal("19"),"USD","MONTH",khmer?"សម្រាប់គូស្វាមីភរិយាដែលចង់រក្សាទុកកំណត់ត្រាពេញលេញ។":"For couples who want the complete ceremony workspace.",5,1000,10,20),
                plan("PRO",new BigDecimal("49"),"USD","MONTH",khmer?"សម្រាប់ក្រុមទទួលភ្ញៀវ និងការត្រួតពិនិត្យហិរញ្ញវត្ថុ។":"For reception teams with finance review and reporting.",20,5000,40,100)
            );
        }
        model.addAttribute("plans",plans); model.addAttribute("plansFallback",fallback); return "public/pricing";
    }
    private static Map<String,Object> plan(String code,BigDecimal price,String currency,String period,String details,
        int events,int guests,int staff,int exports) {
        return Map.of("code",code,"price",price,"currency",currency,"period",period,"details",details,
            "event_limit",events,"guest_limit",guests,"staff_limit",staff,"export_limit",exports);
    }
    @GetMapping(value="/sitemap.xml",produces="application/xml")
    @ResponseBody
    public String sitemap(HttpServletRequest request) {
        String origin=org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromContextPath(request).build().toUriString();
        var xml=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">");
        for(String path:List.of("/","/about","/features","/pricing","/help","/faq","/contact","/privacy-policy","/terms"))
            xml.append("<url><loc>").append(org.springframework.web.util.HtmlUtils.htmlEscape(origin+path)).append("</loc></url>");
        return xml.append("</urlset>").toString();
    }
    @GetMapping("/contact") public String contact() { return "public/contact"; }
    @PostMapping("/contact") public String contact(@RequestParam String name,@RequestParam String email,@RequestParam String subject,
        @RequestParam String message,@RequestParam(defaultValue="") String website,HttpServletRequest request,RedirectAttributes flash) {
        try {
            if (!limits.allow("contact:"+request.getRemoteAddr(),5,600)) throw new IllegalArgumentException("Please wait before sending another request.");
            if (website.isEmpty()) platform.contact(name,email,subject,message);
            flash.addFlashAttribute("success","Your request has been received.");
        } catch (IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        return "redirect:/contact";
    }
    @PostMapping("/language") public String language(@RequestParam String locale,@RequestParam(defaultValue="/") String page,
        Principal principal,HttpServletRequest request,HttpServletResponse response) {
        Rules.choice(locale,"en","km");
        locales.setLocale(request,response,Locale.forLanguageTag(locale));
        if (principal!=null) identity.language(principal.getName(),locale);
        // Keep the current local screen without carrying query strings or public access tokens.
        return "redirect:"+ViewAdvice.languageReturnPath(page);
    }
    @GetMapping("/login") public String login() { return "auth/login"; }
    @GetMapping("/register") public String register(Model model,Locale locale) {
        model.addAttribute("terms",platform.published("terms",lang(locale))); return "auth/register";
    }
    @PostMapping("/register")
    public String register(@RequestParam String name,@RequestParam String email,@RequestParam String password,@RequestParam String confirm,
        @RequestParam(required=false) String phone,@RequestParam(required=false) Long terms,Locale locale,HttpServletRequest request,RedirectAttributes flash) {
        try {
            if (!limits.allow("register:"+request.getRemoteAddr(),20,300)) throw new IllegalArgumentException("Please wait before registering again.");
            identity.register(name,email,phone,password,confirm,lang(locale),terms);
            flash.addFlashAttribute("success","Account created. Sign in to continue.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        catch (DataIntegrityViolationException ex) { flash.addFlashAttribute("error","Unable to register this account."); }
        return "redirect:/register";
    }
    @GetMapping({"/forgot-password","/resend-verification","/verify-email","/reset-password"})
    public String recovery(HttpServletRequest request,HttpServletResponse response,@RequestParam(defaultValue="") String token,Model model) {
        response.setHeader("Referrer-Policy","no-referrer"); response.setHeader("Cache-Control","no-store");
        model.addAttribute("route",request.getServletPath()); model.addAttribute("token",token);
        model.addAttribute("available",identity.mailAvailable()); return "auth/recovery";
    }
    @PostMapping({"/forgot-password","/resend-verification"})
    public String requestMail(@RequestParam String email,HttpServletRequest request,RedirectAttributes flash) {
        if (!identity.mailAvailable()) { flash.addFlashAttribute("error","Account email delivery is unavailable."); }
        else {
            if (limits.allow("mail:"+request.getRemoteAddr(),12,600)) {
                try { identity.request(email,request.getServletPath().equals("/forgot-password")?"RESET":"VERIFY"); }
                catch (IllegalArgumentException ignored) { /* The public response must not disclose account existence. */ }
            }
            flash.addFlashAttribute("success","If your account is eligible, check your email for a link. Delivery can take a few minutes.");
        }
        return "redirect:"+request.getServletPath();
    }
    @PostMapping({"/verify-email","/reset-password"})
    public String finish(@RequestParam String token,@RequestParam(required=false) String password,@RequestParam(required=false) String confirm,
        HttpServletRequest request,RedirectAttributes flash) {
        try {
            identity.consume(token,request.getServletPath().equals("/verify-email"),password,confirm);
            flash.addFlashAttribute("success","Account updated. Sign in to continue.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return "redirect:"+(request.getServletPath().equals("/verify-email")?"/resend-verification":"/forgot-password");
        }
    }
}


