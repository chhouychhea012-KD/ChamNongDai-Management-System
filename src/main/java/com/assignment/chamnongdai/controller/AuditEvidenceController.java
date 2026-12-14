package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.AuditEvidence;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class AuditEvidenceController {
    private final AuditEvidence audit;
    private final Access access;
    public AuditEvidenceController(AuditEvidence audit,Access access){this.audit=audit;this.access=access;}

    public record Field(String name,Object value){}
    @GetMapping({"/events/{event}/audit/entries/{id}","/admin/audit/entries/{id}"})
    public String detail(@PathVariable(required=false) Long event,@PathVariable long id,Principal principal,Model model){
        var entry=audit.detail(event,access.id(principal),id);
        model.addAttribute("auditFields",java.util.stream.Stream.of("id","action","issued_utc","actor_id","target_type","target_id","outcome","correlation_id")
                .map(key->new Field(key,entry.get(key))).toList());
        model.addAttribute("entry",entry);
        model.addAttribute("back",event==null?"/admin/audit":"/events/"+event+"/audit");
        return "audit/detail";
    }
    @GetMapping({"/events/{event}/audit/anomalies","/admin/audit/anomalies"})
    public String anomalies(@PathVariable(required=false) Long event,Principal principal,Model model){
        model.addAttribute("signals",audit.anomalies(event,access.id(principal)));
        model.addAttribute("back",event==null?"/admin/audit":"/events/"+event+"/audit");
        return "audit/anomalies";
    }
}
