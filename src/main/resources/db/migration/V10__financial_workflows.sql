ALTER TABLE wedding DROP CONSTRAINT wedding_status_check;
ALTER TABLE wedding ADD CHECK (status IN ('DRAFT','PREPARING','READY','ACTIVE','RECONCILING','COMPLETED','ARCHIVED','CANCELLED'));
ALTER TABLE wedding ADD COLUMN cancellation_reason varchar(500);
ALTER TABLE gift ADD COLUMN request_hash char(64);
ALTER TABLE payment ADD COLUMN decision_reason varchar(500), ADD COLUMN decided_at timestamptz;
ALTER TABLE adjustment ADD COLUMN decision_reason varchar(500), ADD COLUMN decided_at timestamptz,
    ADD COLUMN executed_by bigint REFERENCES app_user, ADD COLUMN executed_at timestamptz,
    ADD COLUMN execution_reference varchar(160);
ALTER TABLE adjustment DROP CONSTRAINT adjustment_status_check;
ALTER TABLE adjustment ADD CHECK (status IN ('PENDING','APPROVED','REJECTED','AUTHORIZED','CANCELLED'));
DROP INDEX one_pending_adjustment;
CREATE UNIQUE INDEX one_pending_adjustment ON adjustment(payment_id) WHERE status IN ('PENDING','AUTHORIZED');
CREATE UNIQUE INDEX unique_digital_refund ON adjustment(event_id,lower(execution_reference))
    WHERE kind='REFUND' AND refund_shift_id IS NULL AND execution_reference IS NOT NULL;
CREATE UNIQUE INDEX unique_cash_source ON cash_movement(event_id,kind,reference_id)
    WHERE reference_id IS NOT NULL;
ALTER TABLE cashier_shift ADD COLUMN recount_requested boolean NOT NULL DEFAULT false;
CREATE TABLE shift_count (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL, shift_id bigint NOT NULL,
    counted_by bigint NOT NULL REFERENCES app_user, counted_at timestamptz NOT NULL DEFAULT now(),
    expected_usd numeric NOT NULL, expected_khr numeric NOT NULL,
    actual_usd numeric NOT NULL, actual_khr numeric NOT NULL, reason varchar(500),
    FOREIGN KEY(event_id,shift_id) REFERENCES cashier_shift(event_id,id)
);
INSERT INTO shift_count(event_id,shift_id,counted_by,expected_usd,expected_khr,actual_usd,actual_khr,reason,counted_at)
SELECT event_id,id,user_id,actual_usd-variance_usd,actual_khr-variance_khr,actual_usd,actual_khr,reason,
       coalesce(closed_at,opened_at,now()) FROM cashier_shift WHERE actual_usd IS NOT NULL;
CREATE TRIGGER shift_count_immutable BEFORE UPDATE OR DELETE ON shift_count FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE VIEW event_financial_totals AS
SELECT event_id, coalesce(sum(amount) FILTER (WHERE currency='USD'),0) AS usd,
       coalesce(sum(amount) FILTER (WHERE currency='KHR'),0) AS khr,
       round(sum(CASE WHEN currency='USD' THEN amount ELSE round(amount/fx,12) END),2) AS equivalent,
       round(sum(CASE WHEN currency='KHR' THEN amount ELSE amount*fx END),0) AS khr_equivalent,
       max(id) AS ledger_cutoff FROM ledger_entry GROUP BY event_id;

CREATE TABLE event_final_report (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, reviewed_by bigint REFERENCES app_user,
    reviewed_at timestamptz NOT NULL DEFAULT now(), audit_cutoff bigint NOT NULL, ledger_cutoff bigint NOT NULL,
    usd numeric NOT NULL,khr numeric NOT NULL,usd_equivalent numeric NOT NULL,khr_equivalent numeric NOT NULL,
    counted_usd numeric NOT NULL,counted_khr numeric NOT NULL,handed_usd numeric NOT NULL,handed_khr numeric NOT NULL,
    variance_usd numeric NOT NULL,variance_khr numeric NOT NULL,
    origin varchar(20) NOT NULL CHECK(origin IN ('REVIEWED','LEGACY')),
    CHECK(origin='LEGACY' OR reviewed_by IS NOT NULL), UNIQUE(event_id,audit_cutoff)
);
CREATE VIEW event_closing_balance AS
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
    WHERE event_id=w.id AND status='CONFIRMED') h ON true;
INSERT INTO event_final_report(event_id,usd,khr,usd_equivalent,khr_equivalent,ledger_cutoff,counted_usd,counted_khr,
       variance_usd,variance_khr,handed_usd,handed_khr,audit_cutoff,origin)
SELECT b.*, 'LEGACY' FROM event_closing_balance b JOIN wedding w ON w.id=b.event_id WHERE w.status IN ('COMPLETED','ARCHIVED');
CREATE TRIGGER final_report_immutable BEFORE UPDATE OR DELETE ON event_final_report FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE TABLE event_rate_history (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,
    fx numeric(14,4) NOT NULL CHECK(fx>0),changed_by bigint REFERENCES app_user,
    effective_at timestamptz NOT NULL DEFAULT now(),source varchar(120) NOT NULL
);
INSERT INTO event_rate_history(event_id,fx,source) SELECT id,fx,'Configured rate at migration' FROM wedding;
CREATE TRIGGER rate_history_immutable BEFORE UPDATE OR DELETE ON event_rate_history FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE FUNCTION invalidate_event_readiness() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE wedding SET status='PREPARING' WHERE id=coalesce(NEW.event_id,OLD.event_id) AND status='READY';
    RETURN NULL;
END; $$;
CREATE TRIGGER readiness_station AFTER INSERT OR UPDATE OR DELETE ON station FOR EACH ROW EXECUTE FUNCTION invalidate_event_readiness();
CREATE TRIGGER readiness_team AFTER INSERT OR UPDATE OR DELETE ON event_member FOR EACH ROW EXECUTE FUNCTION invalidate_event_readiness();
