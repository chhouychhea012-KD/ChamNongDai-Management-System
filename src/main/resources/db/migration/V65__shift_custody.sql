ALTER TABLE cashier_shift ADD opening_source varchar(160),ADD opening_from bigint REFERENCES app_user;
CREATE TRIGGER opening_custody_immutable BEFORE UPDATE OF opening_source,opening_from ON cashier_shift
FOR EACH ROW WHEN (OLD.opening_source IS DISTINCT FROM NEW.opening_source OR OLD.opening_from IS DISTINCT FROM NEW.opening_from)
EXECUTE FUNCTION deny_mutation();

ALTER TABLE shift_count ADD holder_id bigint REFERENCES app_user,ADD destination varchar(160),
    ADD CHECK (destination IS NULL OR holder_id IS NOT NULL),
    ADD UNIQUE(event_id,id,holder_id,counted_by),ADD UNIQUE(event_id,id,counted_by);
CREATE INDEX shift_count_latest ON shift_count(event_id,shift_id,id DESC);
CREATE TABLE shift_custody_receipt (
    count_id bigint PRIMARY KEY,event_id bigint NOT NULL,received_by bigint NOT NULL,counted_by bigint NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now(),CHECK (received_by<>counted_by),
    FOREIGN KEY(event_id,count_id,received_by,counted_by) REFERENCES shift_count(event_id,id,holder_id,counted_by)
);
CREATE TRIGGER shift_custody_receipt_immutable BEFORE UPDATE OR DELETE ON shift_custody_receipt
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE shift_custody_withdrawal (
    count_id bigint PRIMARY KEY,event_id bigint NOT NULL,counted_by bigint NOT NULL,
    reason varchar(240) NOT NULL,withdrawn_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,count_id,counted_by) REFERENCES shift_count(event_id,id,counted_by)
);
CREATE TRIGGER shift_custody_withdrawal_immutable BEFORE UPDATE OR DELETE ON shift_custody_withdrawal
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE VIEW final_shift_custody AS
    SELECT s.event_id,s.id AS shift_id,s.user_id AS cashier,c.id AS count_id,c.counted_by,
        CASE WHEN x.count_id IS NULL THEN c.holder_id ELSE c.counted_by END AS holder_id,c.holder_id AS selected_holder,
        CASE WHEN x.count_id IS NULL THEN c.destination END AS destination,
        c.actual_usd,c.actual_khr,s.closed_at,r.received_at,x.withdrawn_at,x.reason AS withdrawal_reason
    FROM cashier_shift s JOIN LATERAL (
        SELECT * FROM shift_count c WHERE c.event_id=s.event_id AND c.shift_id=s.id ORDER BY c.id DESC LIMIT 1
    ) c ON true LEFT JOIN shift_custody_receipt r ON r.count_id=c.id LEFT JOIN shift_custody_withdrawal x ON x.count_id=c.id
    WHERE s.status='CLOSED' AND c.holder_id IS NOT NULL;
