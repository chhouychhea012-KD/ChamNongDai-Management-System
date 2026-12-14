package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminDirectory {
    private final Store db;
    private final PlatformService platform;
    public AdminDirectory(Store db,PlatformService platform){this.db=db;this.platform=platform;}
    private boolean superAdmin(long actor) {return db.exists("SELECT id FROM app_user WHERE id=? AND role='SUPER_ADMIN' AND enabled",actor);}

    public Map<String,Object> detail(long actor,long id,int page) {
        platform.authorize(actor,false);
        var account=db.one("SELECT id,display_name,email,role,lifecycle,created_at,verified_at,last_login FROM app_user WHERE id=?",id);
        boolean root=superAdmin(actor);
        if(!root && actor!=id && !"CLIENT".equals(account.get("role")))throw new AccessDeniedException("Protected account");
        boolean profile=platform.permitted(actor,"account.profile");
        if(profile)account.putAll(db.one("SELECT name_km,phone,postal_address FROM app_user WHERE id=?",id));
        var history=db.rows("""
            SELECT a.created_at,a.action,u.display_name FROM audit_log a JOIN app_user u ON u.id=a.actor_id
            WHERE a.event_id IS NULL AND ((a.actor_id=? AND a.action IN ('PASSWORD_CHANGED','ACCOUNT_CLOSED','EMAIL_CHANGED','PROFILE_UPDATED'))
            OR (a.action IN ('ACCOUNT_CREATED','ACCOUNT_RENAMED','ACCOUNT_STATUS','ADMIN_PROFILE_UPDATED','PLATFORM_ROLE_CHANGED',
            'ACCOUNT_INVITATION_REVOKED','ADMIN_GRANT_ADDED','ADMIN_GRANT_REVOKED') AND split_part(a.detail,' / ',1)=?))
            ORDER BY a.id DESC LIMIT 26 OFFSET ?
            """,id,Long.toString(id),PlatformService.offset(page));
        var grants=root && "ADMIN".equals(account.get("role"))?db.rows("""
            SELECT DISTINCT ON(permission) permission,granted FROM admin_grant_change WHERE user_id=? ORDER BY permission,id DESC
            """,id).stream().filter(r->Boolean.TRUE.equals(r.get("granted"))).map(r->r.get("permission")).toList():List.of();
        var grantHistory=root?db.rows("""
            SELECT c.permission,c.granted,c.reason,c.created_at,u.display_name FROM admin_grant_change c JOIN app_user u ON u.id=c.actor_id
            WHERE c.user_id=? ORDER BY c.id DESC LIMIT 50
            """,id):List.of();
        return Map.of("person",account,"editProfile",profile && actor!=id && !"SUPER_ADMIN".equals(account.get("role")),
            "root",root,"history",history.stream().limit(25).toList(),"more",history.size()>25,"page",page,
            "catalog",PlatformService.DELEGABLE,"grants",grants,"grantHistory",grantHistory);
    }
    public void update(long actor,long target,String name,String khmer,String phone,String address) {
        platform.require(actor,"account.profile");
        var row=db.one("SELECT role FROM app_user WHERE id=? FOR UPDATE",target);
        if(actor==target || "SUPER_ADMIN".equals(row.get("role")) || (!superAdmin(actor) && !"CLIENT".equals(row.get("role"))))
            throw new AccessDeniedException("Protected account");
        db.update("UPDATE app_user SET display_name=?,name_km=?,phone=?,postal_address=? WHERE id=?",
            Rules.text(name,120),Rules.optional(khmer,120),Rules.optional(phone,40),Rules.optional(address,320),target);
        AuditTrail.target(db,null,actor,"ADMIN_PROFILE_UPDATED",Long.toString(target),"ACCOUNT",target);
    }
    public void role(long actor,long target,String role,String reason) {
        platform.authorize(actor,true);
        role=Rules.choice(role,"ADMIN","CLIENT");
        reason=Rules.text(reason,240);
        var row=db.one("SELECT role,lifecycle,verified_at FROM app_user WHERE id=? FOR UPDATE",target);
        if(actor==target || "SUPER_ADMIN".equals(row.get("role")) || !"ACTIVE".equals(row.get("lifecycle")))
            throw new AccessDeniedException("Protected account");
        if(role.equals(row.get("role")))return;
        if(role.equals("ADMIN") && row.get("verified_at")==null)throw new IllegalArgumentException("Verify the account email before promotion.");
        if("ADMIN".equals(row.get("role"))) for(String key:PlatformService.DELEGABLE)platform.delegate(actor,target,key,false,reason);
        db.update("UPDATE app_user SET role=? WHERE id=?",role,target);
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",target);
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL",target);
        AuditTrail.record(db,null,actor,"PLATFORM_ROLE_CHANGED",target+" / "+row.get("role")+" -> "+role+" / "+reason,
                "ACCOUNT",target,"SUCCESS",java.util.Map.of("role",row.get("role")),java.util.Map.of("role",role),reason);
    }
}
