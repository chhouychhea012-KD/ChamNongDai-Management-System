ALTER TABLE gift ADD COLUMN station_at_receipt bigint,ADD COLUMN station_name_at_receipt varchar(120);
UPDATE gift g SET station_at_receipt=s.station_id,station_name_at_receipt=st.name
FROM payment p JOIN cashier_shift s ON s.id=p.shift_id JOIN station st ON st.id=s.station_id
WHERE p.gift_id=g.id AND p.event_id=g.event_id;
CREATE FUNCTION snapshot_gift_station() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT s.station_id,st.name INTO NEW.station_at_receipt,NEW.station_name_at_receipt
    FROM cashier_shift s JOIN station st ON st.id=s.station_id WHERE s.event_id=NEW.event_id
        AND s.user_id=NEW.created_by AND s.status='OPEN';
    RETURN NEW;
END $$;
CREATE TRIGGER gift_station_snapshot BEFORE INSERT ON gift FOR EACH ROW EXECUTE FUNCTION snapshot_gift_station();

CREATE TABLE gift_identity_request (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,gift_id bigint NOT NULL,
    previous_revision bigint NOT NULL,requested_by bigint NOT NULL REFERENCES app_user,requested_at timestamptz NOT NULL DEFAULT now(),
    giver varchar(160) NOT NULL,side varchar(10) NOT NULL CHECK(side IN ('BRIDE','GROOM','SHARED')),group_name varchar(120),
    reason varchar(500) NOT NULL,request_key uuid NOT NULL UNIQUE,
    status varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    reviewed_by bigint REFERENCES app_user,reviewed_at timestamptz,decision_reason varchar(500),
    FOREIGN KEY(event_id,gift_id) REFERENCES gift(event_id,id),CHECK(reviewed_by<>requested_by)
);
CREATE UNIQUE INDEX one_pending_gift_identity ON gift_identity_request(gift_id) WHERE status='PENDING';
CREATE INDEX latest_gift_identity ON gift_identity_request(gift_id,id DESC) WHERE status='APPROVED';
CREATE VIEW effective_gift AS
SELECT g.id,g.event_id,g.guest_id,g.created_by,g.created_at,g.note,g.request_key,
       g.giver_name AS original_giver,g.side AS original_side,g.guest_group_at_receipt AS original_group,
       coalesce(a.giver,g.giver_name) AS giver_name,coalesce(a.side,g.side) AS side,
       CASE WHEN a.id IS NULL THEN g.guest_group_at_receipt ELSE a.group_name END AS group_label,
       coalesce(a.id,0) AS identity_revision,g.station_at_receipt,g.station_name_at_receipt
FROM gift g LEFT JOIN LATERAL (SELECT r.id,r.giver,r.side,r.group_name FROM gift_identity_request r
    WHERE r.gift_id=g.id AND r.status='APPROVED' ORDER BY r.id DESC LIMIT 1) a ON true;
ALTER TABLE item_history ADD COLUMN before_values jsonb,ADD COLUMN after_values jsonb;
ALTER TABLE gift_item ADD COLUMN revision_no bigint NOT NULL DEFAULT 1;
ALTER TABLE report_export_job ADD COLUMN gift_status varchar(30) NOT NULL DEFAULT 'ALL',
    ADD COLUMN currency varchar(3) NOT NULL DEFAULT 'ALL',ADD COLUMN method varchar(10) NOT NULL DEFAULT 'ALL',
    ADD COLUMN group_label varchar(120), ADD COLUMN station bigint,ADD COLUMN cashier bigint,
    ADD COLUMN date_from date,ADD COLUMN date_through date,ADD COLUMN sort_order varchar(10) NOT NULL DEFAULT 'NEWEST';

CREATE OR REPLACE VIEW event_closing_balance AS
SELECT w.id AS event_id,coalesce(t.usd,0) AS usd,coalesce(t.khr,0) AS khr,
       coalesce(t.equivalent,0) AS usd_equivalent,coalesce(t.khr_equivalent,0) AS khr_equivalent,
       coalesce(t.ledger_cutoff,0) AS ledger_cutoff,
       coalesce(s.counted_usd,0) AS counted_usd,coalesce(s.counted_khr,0) AS counted_khr,
       coalesce(s.variance_usd,0) AS variance_usd,coalesce(s.variance_khr,0) AS variance_khr,
       coalesce(h.handed_usd,0) AS handed_usd,coalesce(h.handed_khr,0) AS handed_khr,
       coalesce((SELECT max(a.id) FROM audit_log a WHERE a.event_id=w.id AND a.action IN
           ('GIFT_RECORDED','PAYMENT_REVIEWED','ADJUSTMENT_REQUESTED','ADJUSTMENT_REVIEWED','REFUND_EXECUTED',
            'HANDOVER_REQUESTED','HANDOVER_REVIEWED','SHIFT_OPENED','SHIFT_COUNTED','SHIFT_VARIANCE_APPROVED',
            'SHIFT_RECOUNT_REQUESTED','REFUND_CANCELLED','GIFT_IDENTITY_REVIEWED','ITEM_UPDATED')),0) AS audit_cutoff
FROM wedding w LEFT JOIN event_financial_totals t ON t.event_id=w.id
LEFT JOIN LATERAL (SELECT sum(actual_usd) AS counted_usd,sum(actual_khr) AS counted_khr,
    sum(variance_usd) AS variance_usd,sum(variance_khr) AS variance_khr FROM cashier_shift
    WHERE event_id=w.id AND status='CLOSED') s ON true
LEFT JOIN LATERAL (SELECT sum(amount) FILTER (WHERE currency='USD') AS handed_usd,
    sum(amount) FILTER (WHERE currency='KHR') AS handed_khr FROM handover
    WHERE event_id=w.id AND status='CONFIRMED' AND destination_shift IS NULL AND destination_account IS NULL) h ON true;
