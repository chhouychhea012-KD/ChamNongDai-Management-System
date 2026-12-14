CREATE FUNCTION notify_financial_decision() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE maker bigint;
BEGIN
    IF TG_TABLE_NAME='payment' THEN
        SELECT coalesce(r.actor_id,g.created_by) INTO maker FROM gift g LEFT JOIN payment_replacement r ON r.new_id=NEW.id WHERE g.id=NEW.gift_id;
    ELSE maker:=NEW.requested_by; END IF;
    INSERT INTO notice_outbox(event_id,recipient,source_key,message)
    VALUES(NEW.event_id,maker,'decision-'||TG_TABLE_NAME||'-'||NEW.id||'-'||NEW.status,'A submitted transaction has a new decision.')
    ON CONFLICT(recipient,source_key) DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER payment_decision_notice AFTER UPDATE OF status ON payment FOR EACH ROW
WHEN (OLD.status IS DISTINCT FROM NEW.status) EXECUTE FUNCTION notify_financial_decision();
CREATE TRIGGER adjustment_decision_notice AFTER UPDATE OF status ON adjustment FOR EACH ROW
WHEN (OLD.status IS DISTINCT FROM NEW.status) EXECUTE FUNCTION notify_financial_decision();
CREATE TRIGGER handover_decision_notice AFTER UPDATE OF status ON handover FOR EACH ROW
WHEN (OLD.status IS DISTINCT FROM NEW.status) EXECUTE FUNCTION notify_financial_decision();
