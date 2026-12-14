package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalTime;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class NoticeDeliveryService {
    private final Store db;
    private final AccountMail mail;
    private final PlatformService platform;
    private final TransactionTemplate transactions;
    public NoticeDeliveryService(Store db,AccountMail mail,PlatformService platform,TransactionTemplate transactions) {
        this.db=db;this.mail=mail;this.platform=platform;this.transactions=transactions;
    }
    public Map<String,Object> preferences(long actor) {
        return db.one("""
            SELECT coalesce(p.email_enabled,false) AS email_enabled,p.quiet_start,p.quiet_end,u.verified_at IS NOT NULL AS verified
            FROM app_user u LEFT JOIN notice_preference p ON p.user_id=u.id WHERE u.id=? AND u.enabled
            """,actor);
    }
    public boolean available(){
        try {return mail.available();}
        catch(IllegalArgumentException invalidConfiguration){return false;}
    }
    @Transactional
    public void save(long actor,boolean email,LocalTime start,LocalTime end) {
        if((start==null)!=(end==null) || (start!=null && start.equals(end))) throw new IllegalArgumentException("Choose distinct start and end times for quiet hours");
        if(email && (!available() || !Boolean.TRUE.equals(preferences(actor).get("verified"))))
            throw new IllegalArgumentException("Configure email delivery and verify your email before opting in");
        db.update("""
            INSERT INTO notice_preference(user_id,email_enabled,quiet_start,quiet_end) VALUES(?,?,?,?)
            ON CONFLICT(user_id) DO UPDATE SET email_enabled=excluded.email_enabled,quiet_start=excluded.quiet_start,quiet_end=excluded.quiet_end
            """,actor,email,start,end);
        if(!email) db.update("UPDATE notice_delivery SET status='DISABLED',finished_at=now() WHERE recipient=? AND status IN ('QUEUED','RETRY_WAIT','UNAVAILABLE')",actor);
    }
    public List<Map<String,Object>> health(long actor) {
        platform.authorize(actor,true);
        return db.rows("SELECT id,notice_id,status,attempts,next_attempt,started_at,finished_at FROM notice_delivery ORDER BY id DESC LIMIT 100");
    }
    @Transactional
    public void retry(long actor,long id) {
        platform.authorize(actor,true);
        if(db.update("UPDATE notice_delivery SET status='QUEUED',retry_count=0,claim_key=NULL,next_attempt=now(),finished_at=NULL WHERE id=? AND status='DEAD_LETTER'",id)!=1)
            throw new IllegalArgumentException("Only failed notifications can be retried");
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'NOTICE_RETRIED',?,?)",actor,Long.toString(id),com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    @Scheduled(fixedDelayString="${app.notice-mail.poll-ms:10000}")
    public void deliver() {
        // A crash after SMTP acceptance has an ambiguous outcome. Require operator review before another send.
        db.update("UPDATE notice_delivery SET status='DEAD_LETTER',claim_key=NULL,finished_at=now() WHERE status='SENDING' AND started_at<now()-interval '10 minutes'");
        db.update("""
            UPDATE notice_delivery d SET status='DISABLED',finished_at=now() WHERE d.status IN ('QUEUED','RETRY_WAIT','UNAVAILABLE')
            AND NOT EXISTS (SELECT 1 FROM notice_preference p JOIN app_user u ON u.id=p.user_id AND u.enabled AND u.verified_at IS NOT NULL
                WHERE p.user_id=d.recipient AND p.email_enabled)
            """);
        if(!available()) {
            db.update("UPDATE notice_delivery SET status='UNAVAILABLE' WHERE status IN ('QUEUED','RETRY_WAIT')");
            return;
        }
        var pending=transactions.execute(tx->db.rows("""
            WITH next AS (
                SELECT d.id,u.email,notice_display_value(u.id,n.event_id,'locale') AS locale
                FROM notice_delivery d JOIN app_user u ON u.id=d.recipient AND u.enabled AND u.verified_at IS NOT NULL
                JOIN user_notice n ON n.id=d.notice_id
                JOIN notice_preference p ON p.user_id=u.id AND p.email_enabled
                CROSS JOIN LATERAL (SELECT (now() AT TIME ZONE notice_display_value(u.id,n.event_id,'timezone'))::time AS local_time) clock
                WHERE d.status IN ('QUEUED','RETRY_WAIT','UNAVAILABLE') AND d.next_attempt<=now() AND (p.quiet_start IS NULL OR
                (CASE WHEN p.quiet_start<p.quiet_end THEN clock.local_time<p.quiet_start OR clock.local_time>=p.quiet_end
                    ELSE clock.local_time>=p.quiet_end AND clock.local_time<p.quiet_start END))
                ORDER BY d.id LIMIT 1 FOR UPDATE OF d SKIP LOCKED
            ) UPDATE notice_delivery d SET status='SENDING',claim_key=gen_random_uuid(),started_at=now(),finished_at=NULL,
                attempts=attempts+1 FROM next WHERE d.id=next.id
            RETURNING d.id,d.delivery_key,d.claim_key,next.email,next.locale
            """));
        if(pending==null||pending.isEmpty()) return;
        var job=pending.getFirst();
        try {
            mail.sendInboxNotice((String)job.get("email"),(String)job.get("locale"),(UUID)job.get("delivery_key"));
        } catch(AccountMail.BeforeDispatchFailure ex) {
            db.update("""
                UPDATE notice_delivery SET status=CASE WHEN retry_count>=2 THEN 'DEAD_LETTER' ELSE 'RETRY_WAIT' END,
                    finished_at=CASE WHEN retry_count>=2 THEN now() END,
                    next_attempt=now()+CASE WHEN retry_count=0 THEN interval '30 seconds' ELSE interval '2 minutes' END,
                    retry_count=retry_count+1,claim_key=NULL WHERE id=? AND claim_key=? AND status='SENDING'
                """,job.get("id"),job.get("claim_key"));
            return;
        } catch(IllegalArgumentException ex) {
            db.update("UPDATE notice_delivery SET status='DEAD_LETTER',claim_key=NULL,finished_at=now() WHERE id=? AND claim_key=? AND status='SENDING'",job.get("id"),job.get("claim_key"));
            return;
        }
        db.update("UPDATE notice_delivery SET status='SENT',claim_key=NULL,finished_at=now() WHERE id=? AND claim_key=? AND status='SENDING'",job.get("id"),job.get("claim_key"));
    }
}
