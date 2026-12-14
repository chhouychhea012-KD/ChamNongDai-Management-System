package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.RequestContextUtils;

@Controller
public class ScopedSettingsController {
    private final ScopedSettings settings;
    private final SettingsGovernance governance;
    private final Access access;
    private final Environment env;
    public ScopedSettingsController(ScopedSettings settings,SettingsGovernance governance,Access access,Environment env){
        this.settings=settings;this.governance=governance;this.access=access;this.env=env;
    }
    private ScopedSettings.Scope scope(Long workspace,Long event,long actor,HttpServletRequest request){
        if(workspace!=null)return new ScopedSettings.Scope("WORKSPACE",workspace);
        if(event!=null)return new ScopedSettings.Scope("EVENT",event);
        return request.getServletPath().startsWith("/admin/")?new ScopedSettings.Scope("PLATFORM",0):new ScopedSettings.Scope("USER",actor);
    }
    @GetMapping({"/admin/settings/preferences","/workspaces/{workspace}/settings","/events/{event}/settings","/profile/settings"})
    public String preferences(@PathVariable(required=false) Long workspace,@PathVariable(required=false) Long event,
                              Principal principal,HttpServletRequest request,Model model){
        long actor=access.id(principal);
        var scope=scope(workspace,event,actor,request);
        model.addAllAttributes(settings.page(scope,actor));model.addAttribute("path",request.getServletPath());
        model.addAttribute("zones",java.time.ZoneId.getAvailableZoneIds().stream().sorted().toList());
        if(event!=null)model.addAllAttributes(governance.finance(event,actor));
        if(scope.name().equals("PLATFORM")){
            model.addAttribute("sessionTimeout",env.getProperty("server.servlet.session.timeout","30m"));
            model.addAttribute("noticeRetention",env.getProperty("app.notifications.archived-retention-days",Integer.class,0));
        }
        return "settings/preferences";
    }
    @PostMapping({"/admin/settings/preferences","/workspaces/{workspace}/settings","/events/{event}/settings","/profile/settings"})
    public String save(@PathVariable(required=false) Long workspace,@PathVariable(required=false) Long event,Principal principal,
                       HttpServletRequest request,HttpServletResponse response,@RequestParam String setting,@RequestParam(defaultValue="") String value,
                       @RequestParam(defaultValue="false") boolean reset,@RequestParam(defaultValue="false") boolean confirmed){
        long actor=access.id(principal);
        var scope=scope(workspace,event,actor,request);
        settings.change(scope,actor,setting,value,reset,confirmed);
        if(scope.name().equals("USER")&&setting.equals("locale")){
            var resolver=RequestContextUtils.getLocaleResolver(request);
            if(resolver!=null)resolver.setLocale(request,response,null);
        }
        return "redirect:"+request.getServletPath();
    }
    @GetMapping("/admin/master-data")
    public String master(Principal p,Model model){model.addAllAttributes(governance.catalog(access.id(p)));return "settings/master";}
    @PostMapping("/admin/master-data")
    public String preset(Principal p,@RequestParam String kind,@RequestParam String code,@RequestParam String en,@RequestParam String km,
                         @RequestParam(defaultValue="false") boolean active){
        governance.preset(access.id(p),kind,code,en,km,active);return "redirect:/admin/master-data";
    }
    @PostMapping("/events/{event}/settings/presets")
    public String usePresets(@PathVariable long event,Principal p){governance.apply(event,access.id(p));return "redirect:/events/"+event+"/settings";}
    @PostMapping("/events/{event}/settings/financial")
    public String financial(@PathVariable long event,Principal p,@RequestParam(defaultValue="") String prefix,
                            @RequestParam(defaultValue="VARIANCE") String countReview,@RequestParam(defaultValue="false") boolean reset,
                            @RequestParam(defaultValue="false") boolean confirmed){
        governance.financial(event,access.id(p),prefix,countReview,reset,confirmed);return "redirect:/events/"+event+"/settings";
    }
}
