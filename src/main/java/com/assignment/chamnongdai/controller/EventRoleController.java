package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.EventRoleService;
import java.security.Principal;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/roles")
public class EventRoleController {
    private final EventRoleService roles;
    private final Access access;

    public EventRoleController(EventRoleService roles, Access access) {
        this.roles = roles;
        this.access = access;
    }

    @GetMapping
    public String view(@PathVariable long event, @RequestParam(required=false) Long member,
                       @RequestParam(defaultValue="ALL") String module, Principal principal, Model model) {
        long actor = access.id(principal);
        model.addAllAttributes(roles.list(event, actor));
        model.addAllAttributes(roles.preview(event, actor, member, module));
        return "event/roles";
    }
    @PostMapping
    public String save(@PathVariable long event, @RequestParam(required=false) Long id,
                       @RequestParam String name, @RequestParam(defaultValue="") String description,
                       @RequestParam(required=false) Set<String> grants, Principal principal) {
        roles.save(event, access.id(principal), id, name, description, grants == null ? Set.of() : grants);
        return "redirect:/events/" + event + "/roles";
    }
    @PostMapping("/copy")
    public String copy(@PathVariable long event, @RequestParam long sourceRole,
                       @RequestParam String name, Principal principal) {
        roles.copy(event, access.id(principal), sourceRole, name);
        return "redirect:/events/" + event + "/roles";
    }

    @PostMapping("/assign")
    public String assign(@PathVariable long event, @RequestParam long member,
                         @RequestParam(required=false) Long role, Principal principal) {
        roles.assign(event, access.id(principal), member, role);
        return "redirect:/events/" + event + "/roles";
    }
    @PostMapping("/deactivate")
    public String deactivate(@PathVariable long event, @RequestParam long id, Principal principal) {
        roles.deactivate(event, access.id(principal), id);
        return "redirect:/events/" + event + "/roles";
    }
}
