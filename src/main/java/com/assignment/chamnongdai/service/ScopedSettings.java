package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import jakarta.servlet.http.HttpServletRequest;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ScopedSettings {
    public static final List<String> KEYS=List.of("locale","timezone","date_style","number_style");
    private static final Pattern ROUTE=Pattern.compile("^/(events|workspaces)/([0-9]{1,18})(?:/.*)?$");
    private final Store db;
    private final Access access;
    private final WorkspaceService spaces;
    private final PlatformService platform;
    private final WeddingService weddings;
    public ScopedSettings(Store db,Access access,WorkspaceService spaces,PlatformService platform,WeddingService weddings){
        this.db=db;this.access=access;this.spaces=spaces;this.platform=platform;this.weddings=weddings;
    }
    public record Scope(String name,long id){}
    private record Context(long workspace,long event,long user){}
    public record Value(String setting,String value,String source){}
    private Context at(Scope scope,long actor,boolean write){
        return switch(scope.name()){
            case "PLATFORM" -> {platform.authorize(actor,true);yield new Context(-1,-1,-1);}
            case "USER" -> {
                if(scope.id()!=actor || !db.exists("SELECT id FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE'",actor))
                    throw new AccessDeniedException("Private account settings");
                yield new Context(-1,-1,actor);
            }
            case "WORKSPACE" -> {
                var w=spaces.scope(scope.id(),actor,write);
                if(!"OWNER".equals(w.get("access_role"))) throw new AccessDeniedException("Workspace owner required");
                yield new Context(scope.id(),-1,-1);
            }
            case "EVENT" -> {
                var e=weddings.lock(scope.id(),actor,"OWNER");
                if(write) weddings.state(e,"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
                yield new Context(e.get("workspace_id")==null?-1:(long)e.get("workspace_id"),scope.id(),-1);
            }
            default -> throw new IllegalArgumentException("Invalid settings scope");
        };
    }
    private List<Value> resolve(Context context){
        var effective=new LinkedHashMap<String,Value>();
        var defaults=Map.of("locale",platform.settings().get("locale"),"timezone","Asia/Phnom_Penh","date_style","ISO","number_style","PLAIN");
        for(String key:KEYS)effective.put(key,new Value(key,defaults.get(key),"PLATFORM"));
        for(var row:db.rows("""
                SELECT scope,setting,value FROM current_display_setting
                WHERE value IS NOT NULL AND ((scope='PLATFORM' AND target=0) OR (scope='WORKSPACE' AND target=?)
                    OR (scope='EVENT' AND target=?) OR (scope='USER' AND target=?))
                ORDER BY CASE scope WHEN 'PLATFORM' THEN 1 WHEN 'WORKSPACE' THEN 2 WHEN 'EVENT' THEN 3 ELSE 4 END
                """,context.workspace(),context.event(),context.user())){
            String key=(String)row.get("setting");
            effective.put(key,new Value(key,(String)row.get("value"),(String)row.get("scope")));
        }
        return List.copyOf(effective.values());
    }
    public Map<String,String> requestValues(HttpServletRequest request){
        String cacheKey=ScopedSettings.class.getName()+".values";
        @SuppressWarnings("unchecked") var cached=(Map<String,String>)request.getAttribute(cacheKey);
        if(cached!=null) return cached;
        long user=-1,event=-1,workspace=-1;
        if(request.getUserPrincipal()!=null){
            var rows=db.rows("SELECT id FROM app_user WHERE email=? AND enabled AND lifecycle='ACTIVE'",request.getUserPrincipal().getName());
            if(!rows.isEmpty()) user=(long)rows.getFirst().get("id");
        }
        var match=ROUTE.matcher(request.getServletPath());
        if(user>0 && match.matches()){
            long id=Long.parseLong(match.group(2));
            if("events".equals(match.group(1))){
                var rows=db.rows("""
                    SELECT w.id,w.workspace_id FROM wedding w WHERE w.id=? AND (w.owner_id=? OR EXISTS(
                      SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=?))
                    """,id,user,user);
                if(!rows.isEmpty()){event=id;Object space=rows.getFirst().get("workspace_id");if(space!=null)workspace=(long)space;}
            }else if(db.exists("SELECT id FROM workspace w WHERE id=? AND (owner_id=? OR EXISTS(SELECT 1 FROM workspace_member m WHERE m.workspace_id=w.id AND m.user_id=?))",id,user,user)) workspace=id;
        }
        var result=new LinkedHashMap<String,String>();
        for(Value v:resolve(new Context(workspace,event,user)))result.put(v.setting(),v.value());
        request.setAttribute(cacheKey,result);
        return result;
    }
    public Map<String,Object> page(Scope scope,long actor){
        var result=new HashMap<String,Object>();
        result.put("values",resolve(at(scope,actor,false)));
        result.put("changes",db.rows("""
            SELECT h.setting,h.prior_value,h.value,h.effective_before,h.effective_after,h.operation,h.effective_at,u.display_name FROM display_setting_change h
            LEFT JOIN app_user u ON u.id=h.actor WHERE h.scope=? AND h.target=? ORDER BY h.id DESC LIMIT 50
            """,scope.name(),scope.id()));
        result.put("scope",scope);return result;
    }
    public void change(Scope scope,long actor,String setting,String value,boolean reset,boolean confirmed){
        Context context=at(scope,actor,true);
        if(!KEYS.contains(setting))throw new IllegalArgumentException("Invalid setting");
        if(reset&&!confirmed)throw new IllegalArgumentException("Confirm the change before continuing");
        value=reset?null:validate(setting,value);
        if("PLATFORM".equals(scope.name()) && "locale".equals(setting)){
            platform.setting(actor,setting,value,reset);
        }else {
            remember(db,scope.name(),scope.id(),actor,setting,value);
            String effective=resolve(context).stream().filter(v->v.setting().equals(setting)).findFirst().orElseThrow().value();
            if(scope.name().equals("WORKSPACE")&&setting.equals("locale"))
                db.update("UPDATE workspace SET locale=? WHERE id=?",effective,scope.id());
            if(scope.name().equals("EVENT")&&setting.equals("locale"))
                db.update("UPDATE wedding SET event_locale=? WHERE id=?",effective,scope.id());
            if(scope.name().equals("USER"))
                db.update("UPDATE app_user SET "+setting+"=? WHERE id=?",effective,actor);
        }
    }
    private static String validate(String key,String value){
        return switch(key){
            case "locale" -> Rules.choice(value,"en","km");
            case "timezone" -> {
                if(value==null || !ZoneId.getAvailableZoneIds().contains(value))throw new IllegalArgumentException("Select a valid timezone.");
                yield value;
            }
            case "date_style" -> Rules.choice(value,"ISO","DMY","MDY");
            default -> Rules.choice(value,"PLAIN","GROUPED","KHMER");
        };
    }
    static void remember(Store db,String scope,long target,long actor,String key,String value){
        // Also serializes a first override when no settings row exists to lock.
        db.rows("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",scope+"/"+target+"/"+key);
        var prior=db.rows("SELECT value FROM current_display_setting WHERE scope=? AND target=? AND setting=?",scope,target,key);
        String previous=prior.isEmpty()?null:(String)prior.getFirst().get("value");
        if(Objects.equals(previous,value))return;
        String inherited=(String)db.one("SELECT inherited_display_value(?,?,?) AS value",scope,target,key).get("value");
        db.update("INSERT INTO display_setting_change(scope,target,setting,prior_value,value,operation,actor,effective_before,effective_after) VALUES(?,?,?,?,?,?,?,?,?)",
                scope,target,key,previous,value,value==null?"RESET":"SET",actor,previous==null?inherited:previous,value==null?inherited:value);
    }
}
