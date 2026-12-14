package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.FamilyHistoryService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/workspaces/{id}/history")
public class FamilyHistoryController {
    private final Access access;
    private final FamilyHistoryService history;
    public FamilyHistoryController(Access access,FamilyHistoryService history){this.access=access;this.history=history;}
    @GetMapping
    public String index(@PathVariable long id,@ModelAttribute FamilyHistoryService.Filter filter,
                        @RequestParam(defaultValue="1") int page,Principal p,Model m){
        m.addAllAttributes(history.directory(id,access.id(p),filter,page));
        return "workspace/history";
    }
    @PostMapping("/contacts")
    public String contact(@PathVariable long id,@ModelAttribute FamilyHistoryService.Contact form,Principal p){
        history.contact(id,access.id(p),form);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/entries")
    public String entry(@PathVariable long id,@ModelAttribute FamilyHistoryService.Entry form,Principal p){
        history.record(id,access.id(p),form);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/contacts/link")
    public String alias(@PathVariable long id,@RequestParam long alias,@RequestParam(required=false) Long canonical,
                        @RequestParam String reason,Principal p) {
        history.alias(id,access.id(p),alias,canonical,reason);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/reminders")
    public String reminder(@PathVariable long id,@RequestParam long contact,@RequestParam String occasion,
                           @RequestParam java.time.LocalDate day,Principal p) {
        history.reminder(id,access.id(p),contact,occasion,day);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/import")
    public String importBook(@PathVariable long id,@RequestParam org.springframework.web.multipart.MultipartFile file,
                             Principal p,org.springframework.web.servlet.mvc.support.RedirectAttributes flash) throws java.io.IOException {
        if(file.getSize()>250000) throw new IllegalArgumentException("Choose a file up to 250 KB");
        int count=history.importBook(id,access.id(p),file.getBytes());
        flash.addFlashAttribute("success",count+" family records imported.");
        return "redirect:/workspaces/"+id+"/history";
    }
    @GetMapping("/export")
    public void export(@PathVariable long id,@ModelAttribute FamilyHistoryService.Filter filter,Principal p,
                       jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        var bytes=history.workbook(id,access.id(p),filter);
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=family-history.xlsx");
        response.getOutputStream().write(bytes);
    }
    @PostMapping("/link")
    public String link(@PathVariable long id,@RequestParam long contact,@RequestParam long event,@RequestParam long guest,Principal p){
        history.link(id,access.id(p),contact,event,guest);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/correct")
    public String correct(@PathVariable long id,@RequestParam long entry,@RequestParam String amount,@RequestParam String reason,Principal p){
        history.correct(id,access.id(p),entry,amount,reason);
        return "redirect:/workspaces/"+id+"/history";
    }
    @PostMapping("/entries/{key}/revise")
    public String revise(@PathVariable long id,@PathVariable long key,@ModelAttribute FamilyHistoryService.Entry entry,
                         @RequestParam String reason,Principal p) {
        history.revise(id,access.id(p),key,entry,reason);return "redirect:/workspaces/"+id+"/history";
    }
    @GetMapping("/entries/{key}/versions")
    public String versions(@PathVariable long id,@PathVariable long key,Principal p,Model model) {
        model.addAttribute("versions",history.versions(id,access.id(p),key));model.addAttribute("spaceId",id);
        return "workspace/history-versions";
    }
    @PostMapping("/archive")
    public String archive(@PathVariable long id,@RequestParam long entry,@RequestParam String reason,Principal p){
        history.archive(id,access.id(p),entry,reason);
        return "redirect:/workspaces/"+id+"/history";
    }
}
