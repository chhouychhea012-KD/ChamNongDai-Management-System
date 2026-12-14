package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.EventAuditDirectory;
import com.assignment.chamnongdai.service.AuditFilter;
import java.io.IOException;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/audit")
public class EventAuditController {
    private final EventAuditDirectory audit;
    private final EventPageContext pages;
    private final Access access;

    public EventAuditController(EventAuditDirectory audit,EventPageContext pages,Access access) {
        this.audit=audit; this.pages=pages; this.access=access;
    }

    @GetMapping
    public String directory(@PathVariable long event,Principal principal,@ModelAttribute("filter") AuditFilter filter,
                            @RequestParam(defaultValue="1") int page,Model model) {
        long actor=access.id(principal);
        var data=audit.page(event,actor,filter,page);
        String role=pages.populate(event,actor,model);
        model.addAttribute("rows",data.rows());
        model.addAttribute("page",page);
        model.addAttribute("throughId",data.throughId());
        model.addAttribute("hasNext",data.hasNext());
        model.addAttribute("canExportAudit",role.equals("OWNER") || role.equals("FINANCE"));
        return "event/audit";
    }

    @GetMapping("/workbook")
    public ResponseEntity<byte[]> workbook(@PathVariable long event,Principal principal,@ModelAttribute AuditFilter filter) throws IOException {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
            .header("Content-Disposition","attachment; filename=event-audit.xlsx")
            .body(audit.export(event,access.id(principal),filter));
    }
}
