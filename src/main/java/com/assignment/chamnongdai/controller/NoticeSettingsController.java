package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.NoticeDeliveryService;
import java.security.Principal;
import java.time.LocalTime;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class NoticeSettingsController {
    private final Access access;
    private final NoticeDeliveryService delivery;
    public NoticeSettingsController(Access access,NoticeDeliveryService delivery){this.access=access;this.delivery=delivery;}
    @GetMapping("/notifications/preferences")
    public String preferences(Principal p,Model m) {
        m.addAttribute("prefs",delivery.preferences(access.id(p)));m.addAttribute("mailAvailable",delivery.available());
        return "dashboard/notice-settings";
    }
    @PostMapping("/notifications/preferences")
    public String save(Principal p,@RequestParam(defaultValue="false") boolean email,@RequestParam(required=false) LocalTime start,
                       @RequestParam(required=false) LocalTime end) {
        delivery.save(access.id(p),email,start,end);
        return "redirect:/notifications/preferences";
    }
    @GetMapping("/admin/notification-deliveries")
    public String health(Principal p,Model m) {
        m.addAttribute("deliveries",delivery.health(access.id(p)));
        return "admin/notice-deliveries";
    }
    @PostMapping("/admin/notification-deliveries/retry")
    public String retry(@RequestParam long id,Principal p) {
        delivery.retry(access.id(p),id);
        return "redirect:/admin/notification-deliveries";
    }
}
