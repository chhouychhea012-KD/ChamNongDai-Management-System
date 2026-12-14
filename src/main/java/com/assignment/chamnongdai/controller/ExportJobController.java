package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/reports/exports")
public class ExportJobController {
    private final Access access;
    private final ExportJobService jobs;
    private final GiftBookService gifts;
    public ExportJobController(Access access,ExportJobService jobs,GiftBookService gifts){this.access=access;this.jobs=jobs;this.gifts=gifts;}
    @GetMapping
    public String list(@PathVariable long event,@ModelAttribute GiftFilter filter,Principal p,Model m) {
        m.addAttribute("jobs",jobs.list(event,access.id(p)));
        m.addAttribute("filter",filter);m.addAttribute("states",GiftFilter.STATES);m.addAttribute("choices",gifts.choices(event,null));m.addAttribute("eventId",event);m.addAttribute("key",UUID.randomUUID());
        return "event/export-jobs";
    }
    @PostMapping
    public String queue(@PathVariable long event,@RequestParam UUID key,@ModelAttribute GiftFilter filter,Principal p) {
        jobs.queue(event,access.id(p),key,filter);
        return "redirect:/events/"+event+"/reports/exports";
    }
    @GetMapping("/{key}")
    public ResponseEntity<byte[]> download(@PathVariable long event,@PathVariable UUID key,Principal p) {
        var file=jobs.download(event,access.id(p),key);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Content-Disposition","attachment; filename=gift-book.xlsx")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(file);
    }
}
