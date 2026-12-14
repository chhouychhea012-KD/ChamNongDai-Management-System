package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoticeRetention {
    private final Store db;
    private final int days;
    public NoticeRetention(Store db,@Value("${app.notifications.archived-retention-days:0}") int days){
        if(days<0)throw new IllegalArgumentException("Notification retention days must be nonnegative");
        this.db=db;this.days=days;
    }
    @Scheduled(fixedDelayString="${app.notifications.retention-poll-ms:3600000}")
    @Transactional
    public void expire(){
        if(days==0)return;
        db.update("""
            WITH due AS (SELECT n.id FROM user_notice n WHERE n.archived AND n.redacted_at IS NULL
                AND n.archived_at<=now()-make_interval(days=>?)
                AND NOT EXISTS(SELECT 1 FROM notice_delivery d WHERE d.notice_id=n.id AND d.status NOT IN ('SENT','DISABLED'))
                ORDER BY n.archived_at,n.id LIMIT 250 FOR UPDATE SKIP LOCKED)
            UPDATE user_notice n SET message='Archived notice text expired.',redacted_at=now() FROM due WHERE n.id=due.id
            """,days);
    }
}
