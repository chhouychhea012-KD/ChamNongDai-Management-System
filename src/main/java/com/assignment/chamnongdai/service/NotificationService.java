package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final Store db;
    public NotificationService(Store db){this.db=db;}

    @Scheduled(fixedDelayString="${app.notifications.calendar-ms:60000}")
    @Transactional
    public void remindUpcoming() {
        db.update("""
            WITH due AS (
                SELECT w.id AS event_id,w.owner_id AS recipient,'ceremony-date-'||w.id||'-'||w.event_date AS key,
                       'Your ceremony is coming up.' AS message
                FROM wedding w WHERE w.status IN ('PREPARING','READY','ACTIVE') AND
                    w.event_date BETWEEN (now() AT TIME ZONE 'Asia/Phnom_Penh')::date AND (now() AT TIME ZONE 'Asia/Phnom_Penh')::date+1
                UNION ALL
                SELECT t.event_id,t.assignee,'task-due-'||t.id||'-'||t.due_date,'Your ceremony task is due.'
                FROM plan_task t JOIN wedding w ON w.id=t.event_id
                WHERE t.status<>'DONE' AND w.status NOT IN ('CANCELLED','COMPLETED','ARCHIVED')
                    AND t.due_date=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date
                    AND (w.owner_id=t.assignee OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=t.event_id AND m.user_id=t.assignee))
            ) INSERT INTO user_notice(recipient,event_id,source_key,message)
            SELECT d.recipient,d.event_id,d.key,d.message FROM due d JOIN app_user u ON u.id=d.recipient AND u.enabled
            WHERE NOT EXISTS(SELECT 1 FROM user_notice n WHERE n.recipient=d.recipient AND n.source_key=d.key)
            ON CONFLICT(recipient,source_key) DO NOTHING
            """);
    }

    @Scheduled(fixedDelayString="${app.notifications.poll-ms:5000}")
    @Transactional
    public void deliver() {
        db.update("""
            WITH due AS (SELECT r.* FROM family_reminder r WHERE r.delivered_at IS NULL AND r.remind_on <=
                (now() AT TIME ZONE 'Asia/Phnom_Penh')::date ORDER BY r.id LIMIT 100 FOR UPDATE SKIP LOCKED),
            sent AS (INSERT INTO user_notice(recipient,message,source_key)
                SELECT r.owner_id,'Upcoming ceremony: '||r.occasion,'family-reminder-'||r.id FROM due r JOIN workspace w ON w.id=r.workspace_id
                JOIN app_user u ON u.id=r.owner_id AND u.enabled WHERE NOT w.archived AND (w.owner_id=u.id OR EXISTS(
                    SELECT 1 FROM workspace_member m WHERE m.workspace_id=w.id AND m.user_id=u.id AND m.family_history))
                ON CONFLICT(recipient,source_key) DO NOTHING)
            UPDATE family_reminder SET delivered_at=now() WHERE id IN (SELECT id FROM due)
            """);
        // Insert and acknowledge the same locked batch in one transaction. An interrupted worker can retry.
        db.update("""
            WITH claimed AS (
                SELECT * FROM notice_outbox WHERE delivered_at IS NULL ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED
            ), delivered AS (
                INSERT INTO user_notice(recipient,event_id,message,source_key)
                SELECT c.recipient,c.event_id,c.message,c.source_key FROM claimed c JOIN app_user u ON u.id=c.recipient AND u.enabled
                JOIN wedding w ON w.id=c.event_id WHERE w.owner_id=u.id OR EXISTS
                (SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=u.id
                   AND (m.role IN ('MANAGER','FINANCE') OR c.source_key LIKE 'decision-%'))
                ON CONFLICT(recipient,source_key) DO NOTHING
            )
            UPDATE notice_outbox SET delivered_at=now() WHERE id IN (SELECT id FROM claimed)
            """);
    }

    public long unreadCount(long actor) {
        return ((Number)db.one("SELECT count(*) AS unread FROM user_notice WHERE recipient=? AND NOT archived AND read_at IS NULL",actor).get("unread")).longValue();
    }

    public List<Map<String,Object>> inbox(long actor,int page,boolean archived) {
        if(page<1) throw new IllegalArgumentException("Invalid page");
        return db.rows("""
            SELECT n.id,n.message,n.created_at,n.read_at,n.archived,w.name,w.id AS event_id
            FROM user_notice n LEFT JOIN wedding w ON w.id=n.event_id AND (w.owner_id=? OR EXISTS(
                SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=?))
            WHERE n.recipient=? AND n.archived=? ORDER BY n.id DESC LIMIT 31 OFFSET ?
            """,actor,actor,actor,archived,(page-1L)*30);
    }
    public void update(long id,long actor,String action) {
        String assignment=switch(Rules.choice(action,"READ","UNREAD","ARCHIVE","RESTORE")) {
            case "READ" -> "read_at=coalesce(read_at,now())";
            case "UNREAD" -> "read_at=NULL";
            case "ARCHIVE" -> "archived=true,archived_at=coalesce(archived_at,now())";
            default -> "archived=false,archived_at=NULL";
        };
        if(db.update("UPDATE user_notice SET "+assignment+" WHERE recipient=? AND id=?",actor,id)!=1)
            throw new IllegalArgumentException("Notification unavailable");
    }
}
