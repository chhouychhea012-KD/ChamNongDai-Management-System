ALTER TABLE station ADD COLUMN code varchar(32), ADD COLUMN location varchar(180),
    ADD COLUMN side varchar(10) CHECK(side IN ('BRIDE','GROOM','SHARED')),
    ADD COLUMN enabled boolean NOT NULL DEFAULT true,
    ADD COLUMN cash_allowed boolean NOT NULL DEFAULT true,ADD COLUMN bank_allowed boolean NOT NULL DEFAULT true,
    ADD COLUMN qr_allowed boolean NOT NULL DEFAULT true;
UPDATE station SET code='ST-' || id;
ALTER TABLE station ALTER COLUMN code SET NOT NULL, ADD UNIQUE(event_id,code),
    ADD CHECK(code ~ '^[A-Z0-9][A-Z0-9_-]{0,31}$');
CREATE FUNCTION default_station_code() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.code IS NULL THEN NEW.code := 'ST-' || NEW.id; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER new_station_code BEFORE INSERT ON station FOR EACH ROW EXECUTE FUNCTION default_station_code();

ALTER TABLE cashier_shift ADD COLUMN station_name_at_open varchar(120), ADD COLUMN station_code_at_open varchar(32);
-- Existing stations had no code at the time of older shifts. Keep that value unknown.
-- Prefer the earliest recorded receipt label available for the shift, falling back to the label at migration.
UPDATE cashier_shift s SET station_name_at_open=coalesce((
    SELECT g.station_name_at_receipt FROM payment p JOIN gift g ON g.id=p.gift_id
    WHERE p.shift_id=s.id AND g.station_name_at_receipt IS NOT NULL ORDER BY g.id LIMIT 1),st.name)
FROM station st WHERE st.id=s.station_id;
ALTER TABLE gift ADD COLUMN station_code_at_receipt varchar(32);
CREATE FUNCTION check_station_at_open() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT st.name,st.code INTO NEW.station_name_at_open,NEW.station_code_at_open FROM station st
    WHERE st.event_id=NEW.event_id AND st.id=NEW.station_id AND st.enabled FOR SHARE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Select an enabled station' USING ERRCODE='23514'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER shift_station_snapshot BEFORE INSERT ON cashier_shift FOR EACH ROW EXECUTE FUNCTION check_station_at_open();
CREATE OR REPLACE FUNCTION snapshot_gift_station() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT s.station_id,st.name,st.code INTO NEW.station_at_receipt,NEW.station_name_at_receipt,NEW.station_code_at_receipt
    FROM cashier_shift s JOIN station st ON st.id=s.station_id WHERE s.event_id=NEW.event_id
        AND s.user_id=NEW.created_by AND s.status='OPEN';
    RETURN NEW;
END $$;
CREATE FUNCTION guard_station_disable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.enabled AND NOT NEW.enabled AND (
        EXISTS(SELECT 1 FROM cashier_shift s WHERE s.station_id=OLD.id AND s.status<>'CLOSED') OR
        EXISTS(SELECT 1 FROM handover h JOIN cashier_shift s ON s.id IN (h.shift_id,h.destination_shift)
               WHERE s.station_id=OLD.id AND h.status='PENDING')) THEN
        RAISE EXCEPTION 'Resolve open shifts and transfers before disabling this station' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER protect_station_disable BEFORE UPDATE OF enabled ON station FOR EACH ROW EXECUTE FUNCTION guard_station_disable();

CREATE TABLE rate_cancellation (
    rate_id bigint PRIMARY KEY REFERENCES event_rate_history,actor bigint NOT NULL REFERENCES app_user,
    reason varchar(240) NOT NULL,cancelled_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER rate_cancellation_immutable BEFORE UPDATE OR DELETE ON rate_cancellation
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE INDEX event_effective_rate ON event_rate_history(event_id,effective_at DESC,id DESC);
CREATE FUNCTION event_fx_at(target bigint,at_time timestamptz) RETURNS numeric LANGUAGE sql STABLE AS $$
    SELECT coalesce((SELECT r.fx FROM event_rate_history r WHERE r.event_id=target AND r.effective_at<=at_time
        AND NOT EXISTS(SELECT 1 FROM rate_cancellation c WHERE c.rate_id=r.id)
        ORDER BY r.effective_at DESC,r.id DESC LIMIT 1),w.fx) FROM wedding w WHERE w.id=target
$$;
CREATE INDEX gift_station_summary ON gift(event_id,station_at_receipt);
