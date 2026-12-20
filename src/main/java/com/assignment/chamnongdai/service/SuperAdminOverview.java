package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Platform aggregates and explicit metadata projections only. No event financial/media access. */
@Service
public class SuperAdminOverview {
    private final Store db;
    private final PlatformService platform;
    private final NotificationService notices;

    public SuperAdminOverview(Store db, PlatformService platform, NotificationService notices) {
        this.db = db; this.platform = platform; this.notices = notices;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String,Object> load(long actor) {
        platform.authorize(actor, true);
        var model = new LinkedHashMap<String,Object>();
        model.put("controlStats", db.one("""
            SELECT now() AS as_of,
              (SELECT count(*) FROM app_user) AS users,
              (SELECT count(*) FROM workspace) AS workspaces,
              (SELECT count(*) FROM wedding) AS events,
              (SELECT count(*) FROM workspace_subscription WHERE status='ACTIVE'
                AND starts_at<=now() AND (ends_at IS NULL OR ends_at>now())) AS active_subscriptions,
              (SELECT count(*) FROM workspace_subscription WHERE status='TRIAL'
                AND starts_at<=now() AND (ends_at IS NULL OR ends_at>now())) AS trials,
              (SELECT count(*) FROM billing_invoice WHERE status='OPEN') AS open_invoices,
              (SELECT count(*) FROM billing_invoice WHERE status='SCHEDULED') AS scheduled_invoices,
              (SELECT count(*) FROM support_ticket) AS tickets,
              (SELECT count(*) FROM support_ticket WHERE status<>'RESOLVED') AS open_tickets,
              (SELECT count(*) FROM app_user WHERE created_at>=now()-interval '7 days') AS new_users,
              (SELECT count(*) FROM audit_log WHERE event_id IS NULL
                AND created_at>=now()-interval '7 days') AS activity
            """));
        model.put("growth", db.rows("""
            WITH days AS (
              SELECT (now() AT TIME ZONE 'Asia/Phnom_Penh')::date - n AS day FROM generate_series(0,13) n
            ), counts AS (
              SELECT d.day,
                (SELECT count(*) FROM app_user WHERE created_at >= (d.day::timestamp AT TIME ZONE 'Asia/Phnom_Penh')
                  AND created_at < ((d.day+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')) AS users,
                (SELECT count(*) FROM workspace WHERE created_at >= (d.day::timestamp AT TIME ZONE 'Asia/Phnom_Penh')
                  AND created_at < ((d.day+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')) AS workspaces,
                (SELECT count(*) FROM wedding WHERE created_at >= (d.day::timestamp AT TIME ZONE 'Asia/Phnom_Penh')
                  AND created_at < ((d.day+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')) AS events
              FROM days d
            ) SELECT *, greatest(1,max(greatest(users,workspaces,events)) OVER ()) AS peak FROM counts ORDER BY day
            """));
        model.put("subscriptionPlans", db.rows("""
            WITH totals AS (
              SELECT p.code, count(*) AS total FROM workspace_subscription s JOIN plan_version p ON p.id=s.plan_id
              WHERE s.status IN ('ACTIVE','TRIAL') AND s.starts_at<=now() AND (s.ends_at IS NULL OR s.ends_at>now())
              GROUP BY p.code
            ) SELECT *,sum(total) OVER () AS overall FROM totals ORDER BY code
            """));
        model.put("eventStates", db.rows("SELECT status,count(*) AS total FROM wedding GROUP BY status ORDER BY status"));
        // Same confirmed-transfer/refund calculation as BillingService.adminPage. Never combine currencies.
        model.put("platformRevenue", db.rows("""
            SELECT p.currency,sum(p.amount) AS total,count(*) AS transfers,sum(r.returned) AS refunded,
              sum(p.amount-r.returned) AS net FROM billing_payment p
            CROSS JOIN LATERAL (SELECT coalesce(sum(amount),0) AS returned FROM billing_refund WHERE payment_id=p.id) r
            GROUP BY p.currency ORDER BY p.currency
            """));
        model.put("recentAccounts", db.rows("""
            SELECT id,display_name,role,lifecycle,created_at FROM app_user ORDER BY created_at DESC,id DESC LIMIT 5
            """));
        model.put("upcomingEvents", db.rows("""
            SELECT w.name,w.event_date,w.status,u.display_name AS owner,s.name AS workspace
            FROM wedding w JOIN app_user u ON u.id=w.owner_id JOIN workspace s ON s.id=w.workspace_id
            WHERE w.event_date >= (now() AT TIME ZONE 'Asia/Phnom_Penh')::date
              AND w.status NOT IN ('CANCELLED','ARCHIVED','COMPLETED')
            ORDER BY w.event_date,w.id LIMIT 5
            """));
        // Raw detail, target IDs, before/after state and event-scoped activity are deliberately excluded.
        model.put("platformActivity", db.rows("""
            SELECT a.action,a.outcome,a.created_at,u.display_name AS actor FROM audit_log a
            LEFT JOIN app_user u ON u.id=a.actor_id WHERE a.event_id IS NULL
            ORDER BY a.created_at DESC,a.id DESC LIMIT 6
            """));
        model.put("controlUnread", notices.unreadCount(actor));
        model.put("superAdminOverview", true);
        return model;
    }
}
