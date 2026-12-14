ALTER TABLE adjustment ADD COLUMN request_key uuid,ADD UNIQUE(event_id,request_key);
ALTER TABLE adjustment DROP CONSTRAINT adjustment_kind_check;
ALTER TABLE adjustment ADD CHECK(kind IN ('CORRECTION','REFUND','VOID'));
ALTER TABLE ledger_entry ADD COLUMN posted_by bigint REFERENCES app_user;
CREATE FUNCTION check_ledger_source() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE p payment; a adjustment;
BEGIN
    SELECT * INTO STRICT p FROM payment WHERE id=NEW.payment_id AND event_id=NEW.event_id;
    IF p.currency<>NEW.currency OR p.fx<>NEW.fx OR p.status<>'CONFIRMED' THEN
        RAISE EXCEPTION 'Ledger currency, historical rate or confirmation mismatch' USING ERRCODE='23514';
    END IF;
    IF NEW.adjustment_id IS NULL THEN
        IF NEW.kind<>'RECEIPT' OR NEW.amount<>p.amount THEN
            RAISE EXCEPTION 'Receipt does not match payment' USING ERRCODE='23514';
        END IF;
    ELSE
        SELECT * INTO STRICT a FROM adjustment WHERE id=NEW.adjustment_id;
        IF a.event_id<>NEW.event_id OR a.payment_id<>p.id OR NEW.kind<>a.kind OR NEW.amount<>a.delta OR
           (NEW.kind IN ('REFUND','VOID') AND NEW.amount>=0) OR (NEW.currency='KHR' AND NEW.amount<>trunc(NEW.amount)) THEN
            RAISE EXCEPTION 'Adjustment posting does not match its source' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER enforce_ledger_source BEFORE INSERT ON ledger_entry FOR EACH ROW EXECUTE FUNCTION check_ledger_source();
