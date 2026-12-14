package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.AnalyticsService;
import com.assignment.chamnongdai.service.GiftFilter;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class AnalyticsController {
    private final AnalyticsService analytics;
    private final Access access;
    public AnalyticsController(AnalyticsService analytics,Access access){this.analytics=analytics;this.access=access;}
    @GetMapping("/events/{event}/analytics")
    public String index(@PathVariable long event,@ModelAttribute GiftFilter filter,
                        @RequestParam(defaultValue="DAY") AnalyticsService.Dimension dimension,Principal p,Model m) {
        m.addAllAttributes(analytics.dashboard(event,access.id(p),filter,dimension));
        return "event/analytics";
    }
}
