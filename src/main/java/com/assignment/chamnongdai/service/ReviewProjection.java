package com.assignment.chamnongdai.service;

/** Shared read-only review records for the scoped dashboard and inbox. */
public final class ReviewProjection {
    private ReviewProjection() {}
    /** Applied to a visible row r and a staff candidate with audience and role aliases. */
    public static final String ELIGIBLE="""
            r.state='PENDING' AND r.maker<>r.audience AND r.excluded IS DISTINCT FROM r.audience
            AND r.role IN ('OWNER','MANAGER','FINANCE')
            AND (r.type<>'ACTIVATION' OR r.role IN ('OWNER','MANAGER')) AND (r.type NOT IN ('FINALIZATION','AMENDMENT') OR r.role IN ('MANAGER','FINANCE'))
            AND NOT EXISTS (
                SELECT 1 FROM current_event_decision ct WHERE ct.event_id=r.event_id AND ct.source_id=r.id AND ct.kind=r.type
                AND ct.mode IN ('SEQUENTIAL','PARALLEL') AND NOT ct.blocked AND (
                  NOT (r.audience=ANY(ct.reviewers)) OR EXISTS(SELECT 1 FROM event_decision_vote v WHERE v.target_id=ct.id AND v.actor_id=r.audience)
                  OR (ct.mode='SEQUENTIAL' AND r.audience IS DISTINCT FROM (SELECT a.uid FROM unnest(ct.reviewers) WITH ORDINALITY a(uid,pos)
                       WHERE NOT EXISTS(SELECT 1 FROM event_decision_vote v WHERE v.target_id=ct.id AND v.actor_id=a.uid)
                       ORDER BY a.pos LIMIT 1))))
            AND NOT EXISTS (
                SELECT 1 FROM planning_review_request pr WHERE pr.event_id=r.event_id
                AND ((r.type='BUDGET' AND pr.budget_id=r.id) OR (r.type='EXPENSE' AND pr.expense_id=r.id))
                AND (NOT (r.audience=ANY(pr.reviewer_ids)) OR EXISTS(SELECT 1 FROM planning_review_decision d WHERE d.request_id=pr.id AND d.reviewer=r.audience)
                    OR (pr.mode='SEQUENTIAL' AND r.audience IS DISTINCT FROM (
                        SELECT v.reviewer FROM unnest(pr.reviewer_ids) WITH ORDINALITY v(reviewer,pos)
                        WHERE NOT EXISTS(SELECT 1 FROM planning_review_decision d WHERE d.request_id=pr.id AND d.reviewer=v.reviewer)
                        ORDER BY v.pos LIMIT 1))))
            """;
    public static final String RECORDS = """
        source_reviews(event_id,id,type,state,maker,opened,route,excluded) AS (
          SELECT p.event_id,p.id,'PAYMENT',p.status,coalesce(rep.actor_id,g.created_by),coalesce(rep.created_at,g.created_at),'/approvals',CASE WHEN rep.new_id IS NOT NULL THEN g.created_by END
            FROM payment p JOIN gift g ON g.id=p.gift_id LEFT JOIN payment_replacement rep ON rep.new_id=p.id WHERE p.method<>'CASH'
          UNION ALL SELECT event_id,id,CASE WHEN prior_report_id IS NOT NULL THEN 'AMENDMENT' ELSE kind END,status,requested_by,created_at,CASE WHEN prior_report_id IS NULL THEN '/approvals' ELSE '/reports' END,NULL FROM adjustment
          UNION ALL SELECT event_id,id,'HANDOVER',status,requested_by,created_at,'/approvals',NULL FROM handover
          UNION ALL SELECT r.event_id,r.id,'RECOVERY',r.status,r.requested_by,r.created_at,'/approvals',s.user_id
            FROM shift_recovery r JOIN cashier_shift s ON s.id=r.shift_id
          UNION ALL SELECT event_id,id,'BUDGET',status,requested_by,created_at,'/planning',NULL FROM budget_allocation
          UNION ALL SELECT event_id,id,'EXPENSE',status,requested_by,created_at,'/planning',NULL FROM plan_expense
            WHERE status<>'DRAFT'
          UNION ALL SELECT event_id,id,'IDENTITY',status,requested_by,requested_at,'/approvals',NULL FROM gift_identity_request
          UNION ALL SELECT event_id,id,'VARIANCE',CASE WHEN recount_requested THEN 'CHANGES_REQUESTED' WHEN status='REVIEW' THEN 'PENDING' ELSE 'CLOSED' END,user_id,
            coalesce(closed_at,opened_at),'/approvals',NULL FROM cashier_shift s
            WHERE (variance_usd<>0 OR variance_khr<>0 OR EXISTS(SELECT 1 FROM current_event_decision ct WHERE ct.event_id=s.event_id AND ct.kind='VARIANCE' AND ct.source_id=s.id))
          UNION ALL SELECT r.event_id,r.id,'ACTIVATION',CASE WHEN r.review_kind='ACTIVE' THEN 'APPROVED'
              WHEN w.status='READY' AND r.id=(SELECT max(i.id) FROM readiness_attestation i WHERE i.event_id=w.id AND i.review_kind='READY') THEN 'PENDING' ELSE 'SUPERSEDED' END,
              r.actor_id,r.created_at,'/readiness',NULL FROM readiness_attestation r JOIN wedding w ON w.id=r.event_id WHERE r.review_kind IN ('READY','ACTIVE')
          UNION ALL SELECT a.event_id,a.id,'FINALIZATION',CASE WHEN EXISTS(SELECT 1 FROM event_final_report f WHERE f.event_id=a.event_id AND f.reviewed_at>=a.created_at)
              THEN 'APPROVED' WHEN w.status='RECONCILING' THEN 'PENDING' ELSE 'SUPERSEDED' END,a.actor_id,a.created_at,'/reports',NULL
              FROM audit_log a JOIN wedding w ON w.id=a.event_id WHERE (a.action='WEDDING_STATUS' AND a.detail LIKE '% -> RECONCILING') OR a.action='FINAL_REVIEW_RESUBMITTED'
          UNION ALL SELECT event_id,id,'PAPER',state,transcriber,created_at,'/paper-intake',NULL FROM paper_intake
        ), records AS (
            SELECT s.event_id,s.id,s.type,CASE WHEN c.id IS NOT NULL THEN 'CHANGES_REQUESTED' ELSE s.state END AS state,
                s.maker,s.opened,s.route,s.excluded FROM source_reviews s LEFT JOIN review_change_request c
                ON c.event_id=s.event_id AND c.kind=s.type AND c.original_id=s.id
        )
        """;
}
