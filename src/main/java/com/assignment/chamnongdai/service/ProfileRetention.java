package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileRetention {
    private static final String ELIGIBLE="""
        FROM app_user u JOIN LATERAL (
            SELECT max(created_at) AS closed_at FROM audit_log WHERE actor_id=u.id AND action='ACCOUNT_CLOSED'
        ) closure ON closure.closed_at IS NOT NULL
        WHERE u.role='CLIENT' AND NOT u.enabled AND u.lifecycle='DEACTIVATED'
          AND closure.closed_at<=now()-make_interval(days=>?)
          AND NOT EXISTS(SELECT 1 FROM profile_redaction p WHERE p.user_id=u.id)
        """;
    private final Store db;
    private final PlatformService platform;
    private final int days;
    private final String policy;

    public ProfileRetention(Store db,PlatformService platform,@Value("${APP_CLOSED_PROFILE_DAYS:-1}") int days,
                            @Value("${APP_CLOSED_PROFILE_POLICY:}") String policy) {
        if (days < -1 || policy.length()>100 || (days>=0 && policy.isBlank()))
            throw new IllegalArgumentException("Configure an approved profile retention period and policy version together.");
        this.db=db; this.platform=platform; this.days=days; this.policy=policy.strip();
    }

    public Map<String,Object> review(long actor) {
        platform.authorize(actor,true);
        var rows=days<0 ? List.of() : db.rows("SELECT u.id,closure.closed_at "+ELIGIBLE+" ORDER BY closure.closed_at,u.id LIMIT 100",days);
        return Map.of("enabled",days>=0,"policy",policy,"days",days,"candidates",rows);
    }

    @Transactional
    public void redact(long actor,long user,boolean confirmed) {
        platform.authorize(actor,true);
        if (days<0 || !confirmed || user==actor) throw new IllegalArgumentException("Approve the eligible closed profile before redaction.");
        db.one("SELECT id FROM app_user WHERE id=? FOR UPDATE",user);
        if (db.exists("SELECT user_id FROM profile_redaction WHERE user_id=?",user)) return;
        if (!db.exists("SELECT u.id "+ELIGIBLE+" AND u.id=?",days,user))
            throw new IllegalArgumentException("This account is outside the approved retention scope.");
        db.update("""
            UPDATE app_user SET email='closed-'||gen_random_uuid()||'@account.invalid',phone_verified_at=NULL,
                display_name='Closed account',name_km=NULL,phone=NULL,postal_address=NULL,avatar_png=NULL,
                mfa_secret=NULL,mfa_last_step=NULL,verified_at=NULL,password_hash='closed-account'
            WHERE id=?
            """,user);
        db.update("UPDATE account_token SET destination=NULL,used_at=coalesce(used_at,now()) WHERE user_id=?",user);
        db.update("DELETE FROM account_phone_change WHERE user_id=?",user);
        db.update("INSERT INTO profile_redaction(user_id,reviewer,policy_version) VALUES(?,?,?)",user,actor,policy);
        AuditTrail.target(db,null,actor,"CLOSED_PROFILE_REDACTED","Closed profile retention policy applied","ACCOUNT",user);
    }
}
