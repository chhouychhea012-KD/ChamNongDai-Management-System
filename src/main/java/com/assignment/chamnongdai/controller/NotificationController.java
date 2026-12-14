package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.NotificationService;
import java.security.Principal;
import java.util.UUID;
import com.assignment.chamnongdai.service.ExternalNotices;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/notifications")
public class NotificationController {
    private final Access access;
    private final NotificationService inbox;
    private final ExternalNotices external;
    public NotificationController(Access access,NotificationService inbox,ExternalNotices external){
        this.access=access;
        this.inbox=inbox;
        this.external=external;
    }
    @PostMapping("/channels")
    public String subscribe(Principal p,@RequestParam String channel,@RequestParam String grant,
                            @RequestParam(defaultValue="false") boolean consent) {
        external.subscribe(access.id(p),channel,grant,consent);
        return "redirect:/notifications";
    }
    @PostMapping("/channels/{id}/revoke")
    public String revoke(Principal p,@PathVariable UUID id) {
        external.revoke(access.id(p),id);
        return "redirect:/notifications";
    }
    @GetMapping
    public String view(Principal p,@RequestParam(defaultValue="1") int page,
                       @RequestParam(defaultValue="false") boolean archived,Model m) {
        long actor = access.id(p);
        var notices=inbox.inbox(actor,page,archived);
        m.addAttribute("channels",external.availableChannels());
        m.addAttribute("subscriptions",external.subscriptions(actor));
        m.addAttribute("deliveries",external.recent(actor));
        m.addAttribute("unread",inbox.unreadCount(actor));
        m.addAttribute("notices",notices.stream().limit(30).toList());
        m.addAttribute("hasNext",notices.size()>30);
        m.addAttribute("page",page);
        m.addAttribute("archived",archived);
        return "dashboard/notifications";
    }
    @PostMapping("/{id}")
    public String update(Principal p,@PathVariable long id,@RequestParam String action) {
        inbox.update(id,access.id(p),action);
        return "redirect:/notifications";
    }
}
