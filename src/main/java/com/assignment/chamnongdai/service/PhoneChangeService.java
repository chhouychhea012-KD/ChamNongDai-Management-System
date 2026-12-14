package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PhoneChangeService {
    private final Store db;
    private final PhoneRelay relay;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transactions;
    private final RequestLimits limits;
    private final SecureRandom random=new SecureRandom();
    public PhoneChangeService(Store db,PhoneRelay relay,PasswordEncoder passwords,TransactionTemplate transactions,RequestLimits limits){
        this.db=db;this.relay=relay;this.passwords=passwords;this.transactions=transactions;this.limits=limits;
    }
    public Map<String,Object> page(long actor,UUID session){
        var state=new HashMap<String,Object>();
        state.put("available",relay.available());
        state.put("account",db.one("SELECT phone,phone_verified_at FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE'",actor));
        var pending=db.rows("SELECT id,right(destination,4) AS suffix,expires_at FROM account_phone_change WHERE user_id=? AND session_key=? AND state='PENDING' AND expires_at>clock_timestamp()",actor,session);
        if(!pending.isEmpty())state.put("pending",pending.getFirst());
        return state;
    }
    static String normalize(String source){
        String phone=source==null?"":source.strip().replaceAll("[ ()-]","");
        if(source==null||source.length()>40||!phone.matches("\\+[1-9][0-9]{7,14}"))throw new IllegalArgumentException("Enter an international phone number starting with +.");
        return phone;
    }
    private String verifier(UUID id,long actor,String phone,String code){
        return relay.digest("verify/"+id+"/"+actor+"/"+phone+"/"+code);
    }
    private Map<String,Object> lockAccount(long actor,UUID session){
        return db.one("""
            SELECT u.password_hash,u.phone,u.phone_verified_at,u.locale FROM app_user u JOIN account_session s ON s.user_id=u.id
            WHERE u.id=? AND u.enabled AND u.lifecycle='ACTIVE' AND s.session_key=? AND s.revoked_at IS NULL
            AND s.expires_at>clock_timestamp() FOR UPDATE OF u,s
            """,actor,session);
    }
    private void destinationLock(String fingerprint){
        db.rows("SELECT pg_advisory_xact_lock(hashtextextended(?,0))","phone/"+fingerprint);
    }
    private boolean claimed(long actor,String phone){
        return db.exists("SELECT id FROM app_user WHERE id<>? AND phone_verified_at IS NOT NULL AND phone=?",actor,phone);
    }
    public boolean request(long actor,UUID session,String source,String password){
        if(!relay.available())throw new IllegalArgumentException("Phone verification is unavailable.");
        String phone=normalize(source),destinationKey=relay.digest("destination/"+phone);
        if(!limits.allow("phone-change-password/"+actor,12,600))throw new IllegalArgumentException("Please wait before requesting another phone code.");
        UUID id=UUID.randomUUID();
        String code=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
        String locale=transactions.execute(tx->{
            var account=lockAccount(actor,session);
            if(password==null||!passwords.matches(password,(String)account.get("password_hash")))throw new IllegalArgumentException("Current password is incorrect.");
            destinationLock(destinationKey);
            if((phone.equals(account.get("phone"))&&account.get("phone_verified_at")!=null)||claimed(actor,phone))
                throw new IllegalArgumentException("Cannot use this phone number.");
            if(db.exists("""
                SELECT 1 FROM account_phone_change WHERE (user_id=? OR destination_key=?) AND created_at>now()-interval '1 hour'
                HAVING max(created_at)>now()-interval '1 minute' OR count(*)>=4
                """,actor,destinationKey))throw new IllegalArgumentException("Please wait before requesting another phone code.");
            db.update("UPDATE account_phone_change SET state='SUPERSEDED',destination=NULL,verifier=NULL WHERE user_id=? AND state IN ('DISPATCH','PENDING')",actor);
            db.update("""
                INSERT INTO account_phone_change(id,user_id,session_key,destination,destination_key,verifier,state,expires_at)
                VALUES(?,?,?,?,?,?,'DISPATCH',clock_timestamp()+interval '10 minutes')
                """,id,actor,session,phone,destinationKey,verifier(id,actor,phone,code));
            return (String)account.get("locale");
        });
        boolean accepted=relay.send(id,phone,code,locale);
        if(!accepted){clear(id,"FAILED");return false;}
        return db.update("UPDATE account_phone_change SET state='PENDING' WHERE id=? AND state='DISPATCH' AND expires_at>clock_timestamp()",id)==1;
    }
    private void clear(UUID id,String state){
        db.update("UPDATE account_phone_change SET state=?,destination=NULL,verifier=NULL WHERE id=? AND state IN ('DISPATCH','PENDING')",state,id);
    }
    @Transactional
    public boolean confirm(long actor,UUID session,UUID id,String code){
        if(!relay.available())return false;
        lockAccount(actor,session);
        var rows=db.rows("""
            SELECT destination,destination_key,verifier,failures FROM account_phone_change WHERE id=? AND user_id=? AND session_key=?
            AND state='PENDING' AND expires_at>clock_timestamp() FOR UPDATE
            """,id,actor,session);
        if(rows.isEmpty())return false;
        var challenge=rows.getFirst();
        String phone=(String)challenge.get("destination");
        boolean matches=code!=null && code.matches("[0-9]{6}") && MessageDigest.isEqual(
            ((String)challenge.get("verifier")).getBytes(StandardCharsets.US_ASCII),verifier(id,actor,phone,code).getBytes(StandardCharsets.US_ASCII));
        if(!matches){
            db.update("UPDATE account_phone_change SET failures=failures+1 WHERE id=?",id);
            if((int)challenge.get("failures")>=4)clear(id,"LOCKED");
            return false;
        }
        destinationLock((String)challenge.get("destination_key"));
        if(claimed(actor,phone)){clear(id,"FAILED");return false;}
        db.update("UPDATE app_user SET phone=?,phone_verified_at=clock_timestamp() WHERE id=?",phone,actor);
        clear(id,"USED");
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",actor);
        AuditTrail.target(db,null,actor,"PHONE_VERIFIED","Verified profile number changed","ACCOUNT",actor);
        return true;
    }
    @Scheduled(fixedDelayString="${app.phone.cleanup-ms:300000}")
    @Transactional
    public void expire(){
        db.update("UPDATE account_phone_change SET state='FAILED',destination=NULL,verifier=NULL WHERE state IN ('DISPATCH','PENDING') AND expires_at<=now()");
        db.update("DELETE FROM account_phone_change WHERE created_at<now()-interval '1 day'");
    }
}
