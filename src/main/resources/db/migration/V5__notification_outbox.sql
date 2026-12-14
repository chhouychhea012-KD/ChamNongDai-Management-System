CREATE TABLE notice_outbox (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding,
    recipient bigint NOT NULL REFERENCES app_user, source_key varchar(180) NOT NULL,
    message varchar(240) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
    delivered_at timestamptz, UNIQUE(recipient,source_key)
);
CREATE INDEX pending_notices ON notice_outbox(id) WHERE delivered_at IS NULL;
CREATE FUNCTION enqueue_event_review() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status='PENDING' THEN
        INSERT INTO notice_outbox(event_id,recipient,source_key,message)
        SELECT NEW.event_id,staff.user_id,TG_TABLE_NAME || '-' || NEW.id,'An event transaction is waiting for review.'
          FROM (SELECT owner_id AS user_id FROM wedding WHERE id=NEW.event_id
                UNION SELECT user_id FROM event_member WHERE event_id=NEW.event_id AND role IN ('FINANCE','MANAGER')) staff
        ON CONFLICT(recipient,source_key) DO NOTHING;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER pending_payment_notice AFTER INSERT ON payment FOR EACH ROW EXECUTE FUNCTION enqueue_event_review();
CREATE TRIGGER pending_adjustment_notice AFTER INSERT ON adjustment FOR EACH ROW EXECUTE FUNCTION enqueue_event_review();
CREATE TRIGGER pending_handover_notice AFTER INSERT ON handover FOR EACH ROW EXECUTE FUNCTION enqueue_event_review();
