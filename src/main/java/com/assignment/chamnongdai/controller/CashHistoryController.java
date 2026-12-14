package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.CashHistoryService;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/cash/history")
public class CashHistoryController {
    private final CashHistoryService history;private final Access access;
    public CashHistoryController(CashHistoryService history,Access access){this.history=history;this.access=access;}
    @GetMapping public String index(@PathVariable long event,@ModelAttribute("filter") CashHistoryService.Filter filter,Principal principal,Model model){
        model.addAttribute("history",history.history(event,access.id(principal),filter));model.addAttribute("eid",event);
        return "event/cash-history";
    }
    @GetMapping("/workbook") public ResponseEntity<byte[]> workbook(@PathVariable long event,@ModelAttribute CashHistoryService.Filter filter,Principal principal) throws IOException{
        byte[] data=history.workbook(event,access.id(principal),filter);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).header("Content-Disposition","attachment; filename=shift-history.xlsx")
                .header("Content-Type","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet").body(data);
    }
    @GetMapping("/handover/{id}") public String receipt(@PathVariable long event,@PathVariable long id,Principal principal,Model model){
        model.addAttribute("record",history.receipt(event,access.id(principal),id));model.addAttribute("eid",event);
        model.addAttribute("columns",List.of("id","status","request_key","source","destination","currency","amount","maker","created_at","reason",
                "receiver","acknowledged_at","reviewer","reviewed_at","withdrawn_at","withdrawal_reason"));
        return "event/handover-receipt";
    }
}
