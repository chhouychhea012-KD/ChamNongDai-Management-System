package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import java.io.IOException;
import java.security.Principal;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/events/{event}")
public class GuestOperationsController {
    private final Access access;
    private final Store db;
    private final InvitationService invitations;
    private final SeatingService seating;
    private final GuestTransferService transfers;
    private final GuestDirectoryService guests;
    private final String publicOrigin;
    private final boolean telegramSharing;
    private final AccountMail mail;
    private final InvitationPaymentInstructions bankInstructions;
    public GuestOperationsController(Access access,Store db,InvitationService invitations,SeatingService seating,GuestTransferService transfers,GuestDirectoryService guests,AccountMail mail,InvitationPaymentInstructions bankInstructions,
            @org.springframework.beans.factory.annotation.Value("${APP_PUBLIC_ORIGIN:}") String publicOrigin,
            @org.springframework.beans.factory.annotation.Value("${INVITATION_TELEGRAM_SHARING:false}") boolean enableTelegramSharing) {
        this.publicOrigin=publicOrigin;this.mail=mail;this.bankInstructions=bankInstructions;
        this.telegramSharing=enableTelegramSharing && publicOrigin.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?");
        this.guests=guests;
        this.access=access; this.db=db; this.invitations=invitations; this.seating=seating; this.transfers=transfers;
    }
    private void heading(long event,long actor,Model model) {
        String role=access.eventRole(event,actor);
        var wedding=db.one("SELECT id,name,status,venue,event_date FROM wedding WHERE id=?",event);
        model.addAttribute("event",wedding);
        model.addAttribute("editable",List.of("DRAFT","PREPARING","READY","ACTIVE").contains(wedding.get("status")));
        model.addAttribute("manager",role.equals("OWNER") || role.equals("MANAGER"));
    }
    @SuppressWarnings("unchecked")
    private void directory(long event,long actor,Model model,Map<String,Object> data,int page,String q) {
        heading(event,actor,model);
        var records=(List<Map<String,Object>>)data.get("directory");
        model.addAllAttributes(data);
        model.addAttribute("directory",records.subList(0,Math.min(records.size(),50)));
        model.addAttribute("hasNext",records.size()>50);
        model.addAttribute("page",page); model.addAttribute("q",q);
    }
    private String change(long event,String path,RedirectAttributes flash,Runnable work) {
        try {work.run();flash.addFlashAttribute("success","Saved successfully");}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());}
        catch(DataIntegrityViolationException ex){flash.addFlashAttribute("error","This change conflicts with another record.");}
        return "redirect:/events/"+event+path;
    }
    @GetMapping("/attendance")
    public String attendance(@PathVariable long event,@RequestParam(defaultValue="") String side,@RequestParam(required=false) Long group,
            @RequestParam(required=false) Long staff,@RequestParam(required=false) java.time.LocalDate date,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="ATTENDANCE") String returnTo,Principal p,Model model) {
        long actor=access.id(p);
        directory(event,actor,model,guests.attendance(event,actor,side,group,staff,date,page),page,"");
        Rules.choice(returnTo,"ATTENDANCE","RECORD");
        model.addAttribute("canRecord",Set.of("OWNER","MANAGER","CASHIER").contains(access.eventRole(event,actor)));
        model.addAttribute("returnTo",returnTo);
        model.addAttribute("canExportAttendance",!access.eventRole(event,actor).equals("CASHIER"));
        model.addAttribute("side",side);model.addAttribute("group",group);model.addAttribute("staff",staff);model.addAttribute("date",date);
        return "event/attendance";
    }
    @GetMapping("/attendance/export")
    public ResponseEntity<String> attendanceCsv(@PathVariable long event,@RequestParam(defaultValue="") String side,@RequestParam(required=false) Long group,
            @RequestParam(required=false) Long staff,@RequestParam(required=false) java.time.LocalDate date,Principal p) {
        return csv("attendance-log.csv",guests.attendanceCsv(event,access.id(p),side,group,staff,date));
    }
    @PostMapping("/attendance/walk-in")
    public String walkIn(@PathVariable long event,@RequestParam String name,@RequestParam String side,@RequestParam(defaultValue="0") int people,
            @RequestParam(defaultValue="false") boolean duplicate,@RequestParam(required=false) String reason,
            @RequestParam(defaultValue="ATTENDANCE") String returnTo,Principal p,RedirectAttributes flash) {
        Rules.choice(returnTo,"ATTENDANCE","RECORD");
        try {
            long actor=access.id(p);
            if(returnTo.equals("RECORD")) {
                long guest=guests.walkInForRecording(event,actor,name,side,people,duplicate,reason);
                return "redirect:/events/"+event+"/record?guest="+guest;
            }
            guests.walkIn(event,actor,name,side,people,duplicate,reason);
            return "redirect:/events/"+event+"/attendance";
        } catch(IllegalArgumentException ex) {
            flash.addFlashAttribute("error",ex.getMessage());
            return "redirect:/events/"+event+"/attendance?returnTo="+returnTo+"#walk-in";
        }
    }
    @PostMapping("/attendance/scan")
    public String scan(@PathVariable long event,@RequestParam String code,Principal p,RedirectAttributes flash) {
        try {long guest=invitations.scan(event,access.id(p),code.strip());return "redirect:/events/"+event+"/guests?q=G-"+guest;}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());return "redirect:/events/"+event+"/guests";}
    }
    @GetMapping("/guests/{guest:[0-9]+}")
    public String detail(@PathVariable long event,@PathVariable long guest,Principal p,Model model) {
        long actor=access.id(p);heading(event,actor,model);model.addAllAttributes(guests.detail(event,actor,guest));return "event/guest-detail";
    }
    @PostMapping("/guests/{guest}/details")
    public String details(@PathVariable long event,@PathVariable long guest,@ModelAttribute GuestDirectoryService.DetailsForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/guests/"+guest,flash,()->guests.details(event,access.id(p),guest,form));
    }
    @PostMapping("/guests/groups/preview")
    public String groupPreview(@PathVariable long event,@RequestParam(defaultValue="GROUP") String action,@RequestParam(required=false) Long group,@RequestParam(required=false) List<Long> selected,Principal p,
            jakarta.servlet.http.HttpSession session,RedirectAttributes flash) {
        try {
            var preview=guests.previewBulk(event,access.id(p),action,group,selected);
            session.setAttribute("guestGroupPreview",preview);
            return "redirect:/events/"+event+"/groups/preview";
        } catch(IllegalArgumentException ex) {flash.addFlashAttribute("error",ex.getMessage());return "redirect:/events/"+event+"/guests";}
    }
    private GuestDirectoryService.BulkPreview currentPreview(long event,long actor,jakarta.servlet.http.HttpSession session) {
        if(!(session.getAttribute("guestGroupPreview") instanceof GuestDirectoryService.BulkPreview preview) || preview.event()!=event ||
                preview.actor()!=actor || java.time.Instant.now().isAfter(preview.expiry())) throw new IllegalArgumentException("Preview has expired.");
        access.require(event,actor,"OWNER","MANAGER");return preview;
    }
    @GetMapping("/groups/preview")
    public String groupPreview(@PathVariable long event,Principal p,jakarta.servlet.http.HttpSession session,Model model) {
        long actor=access.id(p);heading(event,actor,model);
        model.addAttribute("preview",currentPreview(event,actor,session));return "event/group-preview";
    }
    @PostMapping("/guests/groups/commit")
    public String groupCommit(@PathVariable long event,@RequestParam UUID key,Principal p,jakarta.servlet.http.HttpSession session,RedirectAttributes flash) {
        long actor=access.id(p);
        return change(event,"/guests",flash,()->{
            var preview=currentPreview(event,actor,session);
            if(!preview.key().equals(key)) throw new IllegalArgumentException("Review a fresh preview.");
            guests.commitBulk(event,actor,preview);session.removeAttribute("guestGroupPreview");
        });
    }
    @GetMapping({"/groups","/relationships"})
    public String groups(@PathVariable long event,Principal p,Model model) {
        long actor=access.id(p);heading(event,actor,model);model.addAttribute("groups",guests.groups(event,actor));
        if(access.permitted(event,actor,"gift.read.all")) model.addAttribute("groupFinances",guests.groupFinancials(event,actor));
        model.addAttribute("relationships",db.rows("SELECT id,label FROM guest_relationship WHERE event_id=? ORDER BY label",event));return "event/groups";
    }
    @PostMapping("/relationships")
    public String relationship(@PathVariable long event,@RequestParam String label,Principal p,RedirectAttributes flash) {
        return change(event,"/groups",flash,()->guests.relationship(event,access.id(p),label));
    }
    @PostMapping("/groups/defaults")
    public String defaultGroups(@PathVariable long event,Principal p,RedirectAttributes flash) {
        return change(event,"/groups",flash,()->guests.defaults(event,access.id(p)));
    }
    @PostMapping("/groups/{id}/settings")
    public String groupSettings(@PathVariable long event,@PathVariable long id,@ModelAttribute GuestDirectoryService.GroupSettings form,Principal p,RedirectAttributes flash) {
        return change(event,"/groups",flash,()->guests.setGroup(event,access.id(p),id,form));
    }
    @GetMapping({"/invitations","/rsvp"})
    public String invitations(@PathVariable long event,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String status,
            @RequestParam(defaultValue="1") int page,Principal p,Model model) {
        long actor=access.id(p);
        directory(event,actor,model,invitations.dashboard(event,actor,status,q,page),page,q);
        model.addAttribute("telegramAvailable",telegramSharing);
        model.addAttribute("status",status);
        return "event/invitations";
    }
    @PostMapping("/invitations/draft")
    public String draft(@PathVariable long event,@ModelAttribute InvitationService.PageForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->invitations.draft(event,access.id(p),form));
    }
    @PostMapping("/invitations/publish")
    public String publish(@PathVariable long event,@ModelAttribute InvitationService.PageForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->invitations.publish(event,access.id(p),form));
    }
    @PostMapping("/invitations/payment-instructions")
    public String paymentInstructions(@PathVariable long event,@RequestParam long account,@RequestParam String identifier,
            @RequestParam(defaultValue="false") boolean consent,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->bankInstructions.publish(event,access.id(p),account,identifier,consent));
    }
    @PostMapping("/invitations/payment-instructions/withdraw")
    public String removeInstructions(@PathVariable long event,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->bankInstructions.withdraw(event,access.id(p)));
    }
    @PostMapping("/invitations/unpublish")
    public String unpublish(@PathVariable long event,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->invitations.unpublish(event,access.id(p)));
    }
    @PostMapping("/invitations/{guest}/share")
    public String share(@PathVariable long event,@PathVariable long guest,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->{
            String token=invitations.issue(event,access.id(p),guest);
            flash.addFlashAttribute("shareToken",token);
            if(publicOrigin.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?"))
                flash.addFlashAttribute("shareQr",InvitationQr.image(publicOrigin+"/invite/"+token));
        });
    }
    @PostMapping("/invitations/{guest}/telegram")
    public String telegram(@PathVariable long event,@PathVariable long guest,@RequestParam(defaultValue="false") boolean agreed,
            Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->{
            if(!telegramSharing || !agreed) throw new IllegalArgumentException("Telegram sharing requires configuration and guest permission.");
            String token=invitations.prepareTelegram(event,access.id(p),guest);
            String shareUrl=java.net.URLEncoder.encode(publicOrigin+"/invite/"+token,java.nio.charset.StandardCharsets.UTF_8);
            flash.addFlashAttribute("telegramComposer","https://t.me/share/url?url="+shareUrl);
        });
    }
    @PostMapping("/invitations/{guest}/consent")
    public String consent(@PathVariable long event,@PathVariable long guest,@RequestParam(defaultValue="") String email,
            @RequestParam(defaultValue="") String source,@RequestParam(defaultValue="false") boolean agreed,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->invitations.consent(event,access.id(p),guest,email,source,agreed));
    }
    @PostMapping("/invitations/{guest}/send")
    public String send(@PathVariable long event,@PathVariable long guest,@RequestParam UUID key,
            @RequestParam(defaultValue="false") boolean reminder,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->{
            var attempt=invitations.prepareDelivery(event,access.id(p),guest,reminder,key);
            if(attempt.token()==null) return;
            try {
                String language="km".equals(org.springframework.context.i18n.LocaleContextHolder.getLocale().getLanguage())?"km":"en";
                mail.sendGuestInvitation(attempt.recipient(),attempt.token(),reminder,language);
                invitations.finishDelivery(attempt.id(),mail.localPreview()?"DEMO_MAILBOX":"SUBMITTED");
            } catch(IllegalArgumentException ex) {
                invitations.finishDelivery(attempt.id(),"UNKNOWN");
                throw new IllegalArgumentException("Email submission could not be confirmed. Check delivery status before retrying.");
            }
        });
    }
    @PostMapping("/invitations/{guest}/revoke")
    public String revoke(@PathVariable long event,@PathVariable long guest,Principal p,RedirectAttributes flash) {
        return change(event,"/invitations",flash,()->invitations.revoke(event,access.id(p),guest));
    }
    @PostMapping("/rsvp/{guest}/update")
    public String staffResponse(@PathVariable long event,@PathVariable long guest,@ModelAttribute InvitationService.ResponseForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/rsvp",flash,()->invitations.staffResponse(event,access.id(p),guest,form));
    }
    @GetMapping({"/seating","/tables"})
    public String seating(@PathVariable long event,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="1") int page,
                          @RequestParam(defaultValue="false") boolean unassigned,Principal p,Model model) {
        long actor=access.id(p);
        directory(event,actor,model,seating.directory(event,actor,q,page,unassigned),page,q);
        model.addAttribute("unassigned",unassigned);
        return "event/seating";
    }
    @GetMapping("/seating/print")
    public String printSeating(@PathVariable long event,Principal p,Model m) {
        long actor=access.id(p);heading(event,actor,m);m.addAttribute("plan",seating.printPlan(event,actor));m.addAttribute("groupTotals",seating.seatingGroups(event,actor));return "event/seating-print";
    }
    @GetMapping("/seating/export.xlsx")
    public ResponseEntity<byte[]> seatingWorkbook(@PathVariable long event,Principal p) throws IOException {
        return ResponseEntity.ok().header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header("Content-Disposition","attachment; filename=\"seating-plan.xlsx\"").cacheControl(CacheControl.noStore()).body(seating.workbook(event,access.id(p)));
    }
    @GetMapping("/seating/export")
    public ResponseEntity<String> seatingExport(@PathVariable long event,Principal p) {
        return csv("seating-directory.csv",seating.export(event,access.id(p)));
    }
    @PostMapping("/tables")
    public String table(@PathVariable long event,@ModelAttribute SeatingService.TableForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/seating",flash,()->seating.saveTable(event,access.id(p),form));
    }
    @PostMapping("/tables/{table}/remove")
    public String remove(@PathVariable long event,@PathVariable long table,Principal p,RedirectAttributes flash) {
        return change(event,"/seating",flash,()->seating.deleteTable(event,access.id(p),table));
    }
    @PostMapping("/seating/assign")
    public String assign(@PathVariable long event,@ModelAttribute SeatingService.AssignmentForm form,Principal p,RedirectAttributes flash) {
        return change(event,"/seating",flash,()->seating.assign(event,access.id(p),form));
    }
    @GetMapping("/guests/import")
    public String importPage(@PathVariable long event,@RequestParam(required=false) Long job,Principal p,Model model) {
        long actor=access.id(p);
        model.addAttribute("history",transfers.history(event,actor));
        if(job!=null) model.addAllAttributes(transfers.inspect(event,actor,job));
        heading(event,actor,model);
        return "event/guest-import";
    }
    @PostMapping("/guests/import/preview")
    public String preview(@PathVariable long event,@RequestParam MultipartFile file,Principal p,RedirectAttributes flash) throws IOException {
        if(file.getSize()>250000) {flash.addFlashAttribute("error","Maximum file size is 250 KB.");return "redirect:/events/"+event+"/guests/import";}
        byte[] content=file.getBytes();
        String filename=Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        String mime=Objects.toString(file.getContentType(),"application/octet-stream").split(";")[0].strip().toLowerCase(Locale.ROOT);
        boolean zip=content.length>=4 && content[0]=='P' && content[1]=='K' && content[2]==3 && content[3]==4;
        boolean expected=zip ? filename.endsWith(".xlsx") && Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/octet-stream").contains(mime)
                : filename.endsWith(".csv") && Set.of("text/csv","text/plain","application/csv","application/vnd.ms-excel","application/octet-stream").contains(mime);
        if(!expected) {flash.addFlashAttribute("error","Choose a CSV or XLSX file with matching contents.");return "redirect:/events/"+event+"/guests/import";}
        try {return "redirect:/events/"+event+"/guests/import?job="+transfers.preview(event,access.id(p),content);}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("error",ex.getMessage());return "redirect:/events/"+event+"/guests/import";}
    }
    @PostMapping("/guests/import/commit")
    public String commit(@PathVariable long event,@RequestParam long job,Principal p,RedirectAttributes flash) {
        return change(event,"/guests/import?job="+job,flash,()->transfers.commit(event,access.id(p),job));
    }
    private ResponseEntity<String> csv(String name,String data) {
        return ResponseEntity.ok().header("Content-Type","text/csv; charset=UTF-8").header("Content-Disposition","attachment; filename=\""+name+"\"").cacheControl(CacheControl.noStore()).body(data);
    }
    @GetMapping("/guests/import/template")
    public ResponseEntity<String> template(@PathVariable long event,Principal p) {
        return csv("guest-template.csv",transfers.csvTemplate(event,access.id(p)));
    }
    @GetMapping("/guests/import/{job}/errors")
    public ResponseEntity<String> errors(@PathVariable long event,@PathVariable long job,Principal p) {
        return csv("guest-import-errors.csv",transfers.errorReport(event,access.id(p),job));
    }
    @GetMapping({"/guests/import/template.xlsx","/guests/export.xlsx"})
    public ResponseEntity<byte[]> workbook(@PathVariable long event,@ModelAttribute GuestSearch filter,Principal p,
            jakarta.servlet.http.HttpServletRequest request) throws IOException {
        boolean template=request.getServletPath().endsWith("/template.xlsx");
        return ResponseEntity.ok().header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header("Content-Disposition","attachment; filename=\""+(template?"guest-template":"guest-directory")+".xlsx\"")
                .cacheControl(CacheControl.noStore()).body(transfers.workbook(event,access.id(p),filter,template));
    }
    @GetMapping("/guests/export")
    public ResponseEntity<String> export(@PathVariable long event,@ModelAttribute GuestSearch filter,Principal p) {
        return csv("guest-directory.csv",transfers.export(event,access.id(p),filter));
    }
}
