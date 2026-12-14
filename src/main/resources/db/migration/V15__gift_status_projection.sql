CREATE VIEW gift_financial_status AS
SELECT g.id AS gift_id,g.event_id,
       CASE WHEN count(p.id)=0 THEN 'ITEM_RECEIVED'
            WHEN bool_or(coalesce(l.refunded,false)) AND bool_and(coalesce(l.net,0)=0)
                 AND count(*) FILTER(WHERE p.status='PENDING')=0 THEN 'REFUNDED'
            WHEN bool_or(coalesce(l.refunded,false)) THEN 'PARTIALLY_REFUNDED'
            WHEN count(*) FILTER(WHERE p.status='CONFIRMED')>0 AND bool_and(coalesce(l.net,0)=0)
                 AND count(*) FILTER(WHERE p.status='PENDING')=0 THEN 'VOIDED'
            WHEN count(*) FILTER(WHERE p.status='CONFIRMED')>0 AND bool_or(p.status<>'CONFIRMED') THEN 'PARTIALLY_CONFIRMED'
            WHEN bool_or(p.status='CONFIRMED') THEN 'CONFIRMED'
            WHEN bool_or(p.status='PENDING') THEN 'PENDING_VERIFICATION'
            ELSE 'REJECTED' END AS financial_status,
       coalesce(sum(p.amount) FILTER(WHERE p.currency='USD' AND p.status='PENDING'),0) AS pending_usd,
       coalesce(sum(p.amount) FILTER(WHERE p.currency='KHR' AND p.status='PENDING'),0) AS pending_khr,
       count(*) FILTER(WHERE p.status='PENDING') AS pending,
       coalesce(sum(l.net) FILTER(WHERE p.currency='USD'),0) AS usd,
       coalesce(sum(l.net) FILTER(WHERE p.currency='KHR'),0) AS khr,
       EXISTS(SELECT 1 FROM gift_item i WHERE i.gift_id=g.id) AS has_items,
       EXISTS(SELECT 1 FROM adjustment a JOIN payment original ON original.id=a.payment_id
              WHERE original.gift_id=g.id AND a.status IN ('PENDING','AUTHORIZED')) AS has_open_request
FROM gift g LEFT JOIN payment p ON p.gift_id=g.id
LEFT JOIN LATERAL (SELECT sum(l.amount) AS net,bool_or(l.kind='REFUND') AS refunded
                   FROM ledger_entry l WHERE l.payment_id=p.id) l ON true
GROUP BY g.id;
