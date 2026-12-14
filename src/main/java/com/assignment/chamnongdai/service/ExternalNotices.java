package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExternalNotices {
    private final Store db;
    private final NoticeRelay relay;

    public ExternalNotices(Store db, NoticeRelay relay) {
        this.db = db;
        this.relay = relay;
    }

    public Set<String> availableChannels() { return relay.channels(); }

    public List<Map<String,Object>> subscriptions(long user) {
        return db.rows("""
            SELECT id,channel,consent_at FROM notice_subscription
            WHERE recipient=? AND revoked_at IS NULL ORDER BY channel
            """,user);
    }

    public List<Map<String,Object>> recent(long user) {
        return db.rows("""
            SELECT d.notice_id,s.channel,d.status FROM external_notice_delivery d
            JOIN notice_subscription s ON s.id=d.subscription WHERE s.recipient=?
            ORDER BY d.notice_id DESC,s.channel LIMIT 20
            """,user);
    }

    @Transactional
    public void subscribe(long user,String channel,String grant,boolean consent) {
        if (!consent) throw new IllegalArgumentException("Confirm external notification delivery.");
        db.one("SELECT id FROM app_user WHERE id=? AND enabled FOR UPDATE",user);
        if (db.exists("SELECT id FROM notice_subscription WHERE recipient=? AND channel=? AND revoked_at IS NULL",user,channel))
            throw new IllegalArgumentException("Disconnect the current channel before replacing it.");
        String alias;
        try {
            alias = relay.claim(channel,grant,user);
        } catch (IOException ex) {
            throw new IllegalArgumentException("The provider has not confirmed this connection.");
        }
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO notice_subscription(id,recipient,channel,provider_alias) VALUES(?,?,?,?)",id,user,channel,alias);
        AuditTrail.record(db,null,user,"EXTERNAL_NOTIFICATION_CONNECTED",channel,"NOTICE_SUBSCRIPTION",id,
            "SUCCESS",null,Map.of("enabled",true),null);
    }

    @Transactional
    public void revoke(long user,UUID id) {
        if (db.update("UPDATE notice_subscription SET revoked_at=now() WHERE id=? AND recipient=? AND revoked_at IS NULL",id,user)!=1)
            throw new IllegalArgumentException("Channel connection unavailable.");
        db.update("""
            UPDATE external_notice_delivery SET status='DISABLED' WHERE subscription=?
              AND status IN ('QUEUED','PENDING','UNAVAILABLE')
            """,id);
        AuditTrail.record(db,null,user,"EXTERNAL_NOTIFICATION_DISCONNECTED","Consent withdrawn","NOTICE_SUBSCRIPTION",id,
            "SUCCESS",Map.of("enabled",true),Map.of("enabled",false),null);
    }

    @Scheduled(fixedDelayString="${app.external-notice.poll-ms:10000}", initialDelayString="${app.external-notice.poll-ms:10000}")
    @Transactional
    public void deliverNext() {
        // Holding the subscription row through this bounded dispatch orders revocation and delivery.
        var jobs = db.rows("""
            SELECT d.id,d.attempts,s.channel,s.provider_alias,s.revoked_at,u.enabled,
                notice_display_value(u.id,n.event_id,'locale') AS locale
            FROM external_notice_delivery d JOIN notice_subscription s ON s.id=d.subscription
            JOIN app_user u ON u.id=s.recipient JOIN user_notice n ON n.id=d.notice_id
            LEFT JOIN notice_preference p ON p.user_id=u.id
            CROSS JOIN LATERAL (SELECT (now() AT TIME ZONE notice_display_value(u.id,n.event_id,'timezone'))::time AS t) clock
            WHERE d.status IN ('QUEUED','PENDING','UNAVAILABLE') AND d.next_attempt<=now()
              AND (s.revoked_at IS NOT NULL OR NOT u.enabled OR p.quiet_start IS NULL OR p.quiet_end IS NULL OR
                CASE WHEN p.quiet_start<p.quiet_end THEN clock.t<p.quiet_start OR clock.t>=p.quiet_end
                     ELSE clock.t>=p.quiet_end AND clock.t<p.quiet_start END)
            ORDER BY d.next_attempt,d.id LIMIT 1 FOR UPDATE OF s,d SKIP LOCKED
            """);
        if (jobs.isEmpty()) return;
        var job=jobs.getFirst();
        String channel=(String)job.get("channel");
        UUID id=(UUID)job.get("id");
        String state;
        if (job.get("revoked_at")!=null || !Boolean.TRUE.equals(job.get("enabled"))) state="DISABLED";
        else if (!relay.channels().contains(channel)) state="UNAVAILABLE";
        else {
            try {
                state=relay.deliver(channel,(String)job.get("provider_alias"),id,(String)job.get("locale"));
            } catch (IOException ex) {
                state="UNAVAILABLE";
            }
        }
        db.update("""
            UPDATE external_notice_delivery SET status=?,attempts=attempts+1,
              next_attempt=now()+make_interval(secs=>least(3600,(attempts+1)*30)) WHERE id=?
            """,state,id);
    }
}
