package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewReminders {
    private final Store db;
    public ReviewReminders(Store db){this.db=db;}
    @Scheduled(fixedDelayString="${app.reviews.reminder-ms:3600000}") @Transactional
    public void send(){
        db.update("WITH "+ReviewProjection.RECORDS+"""
                , staff AS (SELECT id event_id,owner_id audience,'OWNER' role FROM wedding
                    UNION SELECT event_id,user_id,role FROM event_member WHERE role IN ('MANAGER','FINANCE')),
                candidates AS (SELECT rec.*,staff.audience,staff.role FROM records rec JOIN staff USING(event_id)
                    JOIN app_user u ON u.id=staff.audience AND u.enabled AND u.lifecycle='ACTIVE'
                    JOIN wedding w ON w.id=rec.event_id AND (w.status NOT IN ('CANCELLED','ARCHIVED','COMPLETED') OR rec.type='AMENDMENT')
                    WHERE rec.state='PENDING' AND rec.opened<now()-interval '24 hours')
                INSERT INTO notice_outbox(event_id,recipient,source_key,message)
                SELECT r.event_id,r.audience,'review-reminder-'||r.event_id||'-'||r.type||'-'||r.id||'-'||(now() AT TIME ZONE 'Asia/Phnom_Penh')::date,
                    'An event review remains pending after 24 hours.' FROM candidates r WHERE
                """+ReviewProjection.ELIGIBLE+" ON CONFLICT(recipient,source_key) DO NOTHING");
    }
}
