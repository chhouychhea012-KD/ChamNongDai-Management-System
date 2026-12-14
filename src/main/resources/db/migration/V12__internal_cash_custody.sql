CREATE TABLE custody_account (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,name varchar(120) NOT NULL,
    custodian_id bigint NOT NULL REFERENCES app_user,UNIQUE(event_id,id),UNIQUE(event_id,name)
);
ALTER TABLE handover ALTER COLUMN shift_id DROP NOT NULL,
    ADD COLUMN source_account bigint,ADD COLUMN destination_account bigint,ADD COLUMN destination_shift bigint,
    ADD COLUMN request_key uuid,ADD COLUMN reason varchar(500),
    ADD COLUMN acknowledged_by bigint REFERENCES app_user,ADD COLUMN acknowledged_at timestamptz,
    ADD COLUMN reviewed_at timestamptz,
    ADD FOREIGN KEY(event_id,source_account) REFERENCES custody_account(event_id,id),
    ADD FOREIGN KEY(event_id,destination_account) REFERENCES custody_account(event_id,id),
    ADD FOREIGN KEY(event_id,destination_shift) REFERENCES cashier_shift(event_id,id),
    ADD CHECK(num_nonnulls(shift_id,source_account)=1 AND num_nonnulls(destination_account,destination_shift)<=1),
    ADD CHECK(source_account<>destination_account AND shift_id<>destination_shift),
    ADD UNIQUE(event_id,request_key), ADD UNIQUE(event_id,id);
CREATE TABLE custody_movement (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,account_id bigint NOT NULL,handover_id bigint NOT NULL,
    currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),
    amount numeric(18,2) NOT NULL CHECK(amount<>0 AND (currency='USD' OR amount=trunc(amount))),
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,account_id) REFERENCES custody_account(event_id,id),
    FOREIGN KEY(event_id,handover_id) REFERENCES handover(event_id,id),
    UNIQUE(handover_id,account_id)
);
CREATE TRIGGER custody_movement_immutable BEFORE UPDATE OR DELETE ON custody_movement FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE VIEW custody_balance AS
SELECT a.*,coalesce(sum(m.amount) FILTER(WHERE m.currency='USD'),0) AS usd,
       coalesce(sum(m.amount) FILTER(WHERE m.currency='KHR'),0) AS khr
FROM custody_account a LEFT JOIN custody_movement m ON m.account_id=a.id GROUP BY a.id;
ALTER TABLE event_final_report ADD COLUMN central_usd numeric NOT NULL DEFAULT 0,
    ADD COLUMN central_khr numeric NOT NULL DEFAULT 0;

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
            'SHIFT_RECOUNT_REQUESTED','REFUND_CANCELLED')),0) AS audit_cutoff
FROM wedding w LEFT JOIN event_financial_totals t ON t.event_id=w.id
LEFT JOIN LATERAL (SELECT sum(actual_usd) AS counted_usd,sum(actual_khr) AS counted_khr,
    sum(variance_usd) AS variance_usd,sum(variance_khr) AS variance_khr FROM cashier_shift
    WHERE event_id=w.id AND status='CLOSED') s ON true
LEFT JOIN LATERAL (SELECT sum(amount) FILTER (WHERE currency='USD') AS handed_usd,
    sum(amount) FILTER (WHERE currency='KHR') AS handed_khr FROM handover
    WHERE event_id=w.id AND status='CONFIRMED' AND destination_shift IS NULL AND destination_account IS NULL) h ON true;
