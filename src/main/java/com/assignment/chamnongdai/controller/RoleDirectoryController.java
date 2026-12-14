package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.WorkspaceService;
import java.security.Principal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class RoleDirectoryController {
    public enum Scope { ALL, PLATFORM, WORKSPACE, EVENT }

    private final Store db;
    private final Access access;
    private final WorkspaceService workspaces;

    public RoleDirectoryController(Store db, Access access, WorkspaceService workspaces) {
        this.db = db;
        this.access = access;
        this.workspaces = workspaces;
    }

    @GetMapping("/admin/roles")
    public String roles(@RequestParam(defaultValue = "ALL") Scope scope, Principal principal, Model model) {
        access.admin(principal, true);
        model.addAttribute("entries", db.rows("""
                SELECT scope, code FROM protected_role_catalog
                WHERE (?='ALL' OR scope=?) ORDER BY scope,code
                """, scope.name(), scope.name()));
        return catalog(model, scope, false);
    }

    @GetMapping("/admin/permissions")
    public String permissions(@RequestParam(defaultValue = "ALL") Scope scope, Principal principal, Model model) {
        access.admin(principal, true);
        model.addAttribute("entries", db.rows("""
                SELECT scope, code FROM delegated_permission_catalog
                WHERE (?='ALL' OR scope=?) ORDER BY scope,code
                """, scope.name(), scope.name()));
        return catalog(model, scope, true);
    }

    private String catalog(Model model, Scope scope, boolean permissions) {
        model.addAttribute("permissions", permissions);
        model.addAttribute("scope", scope.name());
        model.addAttribute("scopes", Scope.values());
        return "admin/role-catalog";
    }

    @GetMapping("/workspaces/{id}/roles")
    public String workspace(@PathVariable long id, Principal principal, Model model) {
        var space = workspaces.scope(id, access.id(principal), false);
        String role = (String) space.get("access_role");
        if (!"OWNER".equals(role) && !"ADMIN".equals(role)) {
            throw new AccessDeniedException("Workspace administration required");
        }
        model.addAttribute("space", space);
        model.addAttribute("editable", "OWNER".equals(role) && !Boolean.TRUE.equals(space.get("archived")));
        model.addAttribute("members", db.rows("""
                SELECT u.id, u.display_name, m.role, m.family_history
                FROM workspace_member m JOIN app_user u ON u.id=m.user_id
                WHERE m.workspace_id=? AND m.user_id<>? ORDER BY u.display_name,u.id
                """, id, space.get("owner_id")));
        return "workspace/roles";
    }

    @GetMapping("/events/{event}/team/roles")
    public String event(@PathVariable long event, Principal principal) {
        access.require(event, access.id(principal), "OWNER");
        return "redirect:/events/" + event + "/roles";
    }
}
