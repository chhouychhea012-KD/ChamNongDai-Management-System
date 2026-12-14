package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.Rules;
import com.assignment.chamnongdai.service.ReviewChanges;
import com.assignment.chamnongdai.service.ReviewProjection;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class ReviewInboxController {
    private final Access access;
    private final Store db;
    private final com.assignment.chamnongdai.service.ReviewDetailService details;
    private final ReviewChanges changes;
    public ReviewInboxController(Access access,Store db,com.assignment.chamnongdai.service.ReviewDetailService details,ReviewChanges changes){this.changes=changes;this.access=access;this.db=db;this.details=details;}
    @GetMapping("/reviews/{event}/{type}/{id}")
    public String detail(@PathVariable long event,@PathVariable String type,@PathVariable long id,Principal principal,Model model){
        long actor=access.id(principal);model.addAllAttributes(details.detail(event,actor,type,id));
        model.addAllAttributes(changes.history(event,actor,type,id));return "dashboard/review-detail";
    }
    @PostMapping("/reviews/{event}/{type}/{id}/changes")
    public String changes(@PathVariable long event,@PathVariable String type,@PathVariable long id,@RequestParam String reason,Principal principal){
        changes.request(event,access.id(principal),type,id,reason);return "redirect:/reviews/"+event+"/"+type+"/"+id;
    }
    @PostMapping("/reviews/{event}/{type}/{id}/revise-planning")
    public String revisePlanning(@PathVariable long event,@PathVariable String type,@PathVariable long id,@RequestParam String amount,
                                 @RequestParam String explanation,Principal principal){
        long revised=changes.revisePlanning(event,access.id(principal),type,id,amount,explanation);
        return "redirect:/reviews/"+event+"/"+type+"/"+revised;
    }
    @PostMapping("/reviews/{event}/FINALIZATION/{id}/revise-final")
    public String reviseFinal(@PathVariable long event,@PathVariable long id,@RequestParam String explanation,Principal principal){
        long revised=changes.reviseFinal(event,access.id(principal),id,explanation);
        return "redirect:/reviews/"+event+"/FINALIZATION/"+revised;
    }
    @PostMapping("/reviews/{event}/PAPER/{id}/revise-paper")
    public String revisePaper(@PathVariable long event,@PathVariable long id,@RequestParam String usd,@RequestParam String khr,
            @RequestParam(defaultValue="") String item,@RequestParam String fx,@RequestParam String explanation,Principal principal){
        long revised=changes.revisePaper(event,access.id(principal),id,usd,khr,item,fx,explanation);
        return "redirect:/reviews/"+event+"/PAPER/"+revised;
    }
    @PostMapping("/reviews/{event}/{type}/{id}/resubmit")
    public String resubmit(@PathVariable long event,@PathVariable String type,@PathVariable long id,
            @RequestParam long revised,@RequestParam String explanation,Principal principal){
        changes.link(event,access.id(principal),type,id,revised,explanation);return "redirect:/reviews/"+event+"/"+type+"/"+revised;
    }
    private static final List<String> TYPES=List.of("PAYMENT","CORRECTION","REFUND","VOID","HANDOVER","RECOVERY",
        "BUDGET","EXPENSE","IDENTITY","VARIANCE","PAPER","ACTIVATION","FINALIZATION","AMENDMENT");
    // Keep action authorization and posting in each domain service. This projection contains identifiers only.
    private static final String QUEUE="WITH " + ReviewProjection.RECORDS + """
        , visible AS (
          SELECT r.*,floor(extract(epoch FROM now()-r.opened)/86400)::int AS age_days,?::bigint AS audience,w.name,CASE WHEN w.owner_id=? THEN 'OWNER' ELSE m.role END AS role
          FROM records r JOIN wedding w ON w.id=r.event_id LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=?
          WHERE (w.owner_id=? OR m.user_id IS NOT NULL)
        ), filtered AS (
          SELECT * FROM visible r WHERE (maker=? OR role IN ('OWNER','MANAGER','FINANCE'))
          AND (?='' OR type=?) AND (cast(? AS bigint) IS NULL OR event_id=?)
          AND (cast(? AS date) IS NULL OR (opened AT TIME ZONE 'Asia/Phnom_Penh')::date>=?)
          AND (cast(? AS date) IS NULL OR (opened AT TIME ZONE 'Asia/Phnom_Penh')::date<=?)
          AND ((?='MINE' AND maker=?) OR (?='DECIDED' AND state NOT IN ('PENDING','AUTHORIZED'))
            OR (?='ELIGIBLE' AND
        """+ReviewProjection.ELIGIBLE+"""
            ))

        )
        """;
    @GetMapping("/reviews")
    public String reviews(Principal principal,Model model,@RequestParam(defaultValue="ELIGIBLE") String mode,
                         @RequestParam(defaultValue="") String type,@RequestParam(required=false) Long event,
                         @RequestParam(required=false) LocalDate start,@RequestParam(required=false) LocalDate end,
                         @RequestParam(defaultValue="1") int page) {
        long actor=access.id(principal);
        Rules.choice(mode,"ELIGIBLE","MINE","DECIDED");
        if(!type.isEmpty() && !TYPES.contains(type) || page<1 || start!=null && end!=null && end.isBefore(start))
            throw new IllegalArgumentException("Invalid review filter");
        Object[] args={actor,actor,actor,actor,actor,type,type,event,event,start,start,end,end,mode,actor,mode,mode};
        model.addAttribute("total",db.one(QUEUE+"SELECT count(*) AS total FROM filtered",args).get("total"));
        Object[] paged=Arrays.copyOf(args,args.length+1);
        paged[args.length]=(page-1L)*40;
        model.addAttribute("records",db.rows(QUEUE+"SELECT * FROM filtered ORDER BY opened DESC,event_id,type,id DESC LIMIT 40 OFFSET ?",paged));
        model.addAttribute("eventOptions",db.rows("""
            SELECT w.id,w.name FROM wedding w WHERE w.owner_id=? OR EXISTS
              (SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=?) ORDER BY w.name,w.id
            """,actor,actor));
        model.addAttribute("mode",mode);model.addAttribute("type",type);model.addAttribute("filterEvent",event);
        model.addAttribute("start",start);model.addAttribute("end",end);model.addAttribute("page",page);model.addAttribute("types",TYPES);
        return "dashboard/reviews";
    }
}
