ALTER TABLE handover DROP CONSTRAINT handover_status_check;
ALTER TABLE handover ADD CHECK(status IN ('PENDING','CONFIRMED','REJECTED','CANCELLED')),
    ADD COLUMN withdrawn_by bigint REFERENCES app_user,ADD COLUMN withdrawal_reason varchar(500),ADD COLUMN withdrawn_at timestamptz;

-- Independent comparisons are intentionally read-only. Discrepancies retain original source IDs.
CREATE VIEW financial_exception AS
SELECT p.event_id,'PAYMENT_POSTING'::text AS check_name,p.id AS source_id,p.currency,
       CASE WHEN p.status='CONFIRMED' THEN p.amount ELSE 0 END AS expected,
       coalesce(sum(l.amount),0) AS observed
FROM payment p LEFT JOIN ledger_entry l ON l.event_id=p.event_id AND l.payment_id=p.id AND l.adjustment_id IS NULL
GROUP BY p.id HAVING coalesce(sum(l.amount),0)<>CASE WHEN p.status='CONFIRMED' THEN p.amount ELSE 0 END
UNION ALL
SELECT a.event_id,'ADJUSTMENT_POSTING',a.id,p.currency,CASE WHEN a.status='APPROVED' THEN a.delta ELSE 0 END,
       coalesce(sum(l.amount),0)
FROM adjustment a JOIN payment p ON p.id=a.payment_id LEFT JOIN ledger_entry l ON l.adjustment_id=a.id
GROUP BY a.id,p.currency HAVING coalesce(sum(l.amount),0)<>CASE WHEN a.status='APPROVED' THEN a.delta ELSE 0 END
UNION ALL
SELECT l.event_id,'POSTING_SOURCE',l.id,l.currency,l.fx,p.fx
FROM ledger_entry l JOIN payment p ON p.id=l.payment_id LEFT JOIN adjustment a ON a.id=l.adjustment_id
WHERE p.currency<>l.currency OR p.fx<>l.fx OR (l.adjustment_id IS NOT NULL AND (a.payment_id<>l.payment_id OR a.kind<>l.kind))
UNION ALL
SELECT l.event_id,'CASH_MOVEMENT',l.id,l.currency,l.amount,coalesce(cm.total,0)
FROM ledger_entry l JOIN payment p ON p.id=l.payment_id AND p.method='CASH' LEFT JOIN adjustment a ON a.id=l.adjustment_id
LEFT JOIN LATERAL (
    SELECT sum(c.amount) total FROM cash_movement c WHERE c.event_id=l.event_id AND c.currency=l.currency
        AND c.shift_id=coalesce(a.refund_shift_id,p.shift_id) AND c.reference_id=coalesce(a.id,p.id)
        AND c.kind=coalesce(a.kind,'GIFT_RECEIPT')) cm ON true
WHERE l.amount<>coalesce(cm.total,0)
UNION ALL
SELECT g.event_id,'RECEIPT_TOTAL',g.id,c.currency,c.printed,coalesce(posted.total,0)
FROM gift g JOIN LATERAL(SELECT usd,khr FROM gift_receipt r WHERE r.gift_id=g.id ORDER BY r.version DESC LIMIT 1) r ON true
CROSS JOIN LATERAL (VALUES ('USD',r.usd),('KHR',r.khr)) c(currency,printed)
LEFT JOIN LATERAL(SELECT sum(l.amount) total FROM ledger_entry l JOIN payment p ON p.id=l.payment_id
    WHERE p.gift_id=g.id AND l.currency=c.currency) posted ON true
WHERE c.printed<>coalesce(posted.total,0);
