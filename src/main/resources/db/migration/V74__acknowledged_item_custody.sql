ALTER TABLE gift_item ADD COLUMN initial_custodian bigint REFERENCES app_user,
    ADD UNIQUE(event_id,id),DROP CONSTRAINT gift_item_custody_status_check,
    ADD CHECK(custody_status IN ('RECEIVED','STORED','HANDED_OVER','PARTIAL','RETURNED'));
-- Older completed transfers stored a free-text recipient. Their opening position needs an explicit physical acknowledgment.
UPDATE gift_item i SET initial_custodian=g.created_by FROM gift g
WHERE g.id=i.gift_id AND i.custody_status IN ('RECEIVED','STORED') AND i.recipient IS NULL;
CREATE FUNCTION capture_item_holder() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT created_by INTO NEW.initial_custodian FROM gift WHERE id=NEW.gift_id AND event_id=NEW.event_id;
    RETURN NEW;
END $$;
CREATE TRIGGER item_origin_holder BEFORE INSERT ON gift_item FOR EACH ROW EXECUTE FUNCTION capture_item_holder();
CREATE TABLE item_transfer(
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,item_id bigint NOT NULL,request_key uuid NOT NULL,
    kind varchar(12) NOT NULL CHECK(kind IN ('HANDOVER','RETURN','CONFIRM')),quantity integer NOT NULL CHECK(quantity BETWEEN 1 AND 10000),
    unit varchar(8) NOT NULL,requested_by bigint NOT NULL REFERENCES app_user,recipient_id bigint NOT NULL REFERENCES app_user,
    reason varchar(240) NOT NULL,location varchar(160),requested_at timestamptz NOT NULL DEFAULT now(),
    CHECK(requested_by<>recipient_id),UNIQUE(event_id,request_key),FOREIGN KEY(event_id,item_id) REFERENCES gift_item(event_id,id)
);
CREATE INDEX item_transfer_parties ON item_transfer(event_id,recipient_id,item_id);
CREATE INDEX item_transfer_stock ON item_transfer(item_id,requested_by);
CREATE TABLE item_transfer_decision(
    transfer_id bigint PRIMARY KEY REFERENCES item_transfer,actor_id bigint NOT NULL REFERENCES app_user,
    outcome varchar(12) NOT NULL CHECK(outcome IN ('ACCEPTED','DECLINED','CANCELLED')),
    reason varchar(240),decided_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER item_transfer_immutable BEFORE UPDATE OR DELETE ON item_transfer FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER item_decision_immutable BEFORE UPDATE OR DELETE ON item_transfer_decision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE FUNCTION enforce_item_receiver() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.outcome IN ('ACCEPTED','DECLINED') AND NOT EXISTS(SELECT 1 FROM item_transfer
        WHERE id=NEW.transfer_id AND recipient_id=NEW.actor_id AND requested_by<>NEW.actor_id)
    THEN RAISE EXCEPTION 'The named recipient must decide' USING ERRCODE='23514'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER item_decision_receiver BEFORE INSERT ON item_transfer_decision FOR EACH ROW EXECUTE FUNCTION enforce_item_receiver();
CREATE VIEW item_custody_balance AS
WITH movement AS (
    SELECT event_id,id AS item_id,initial_custodian AS holder,quantity AS held,0 AS reserved FROM gift_item WHERE initial_custodian IS NOT NULL
    UNION ALL
    SELECT t.event_id,t.item_id,t.requested_by,CASE WHEN d.outcome='ACCEPTED' THEN -t.quantity ELSE 0 END,
        CASE WHEN d.transfer_id IS NULL THEN t.quantity ELSE 0 END
        FROM item_transfer t LEFT JOIN item_transfer_decision d ON d.transfer_id=t.id WHERE t.kind<>'CONFIRM'
    UNION ALL
    SELECT t.event_id,t.item_id,t.recipient_id,t.quantity,0 FROM item_transfer t JOIN item_transfer_decision d
        ON d.transfer_id=t.id AND d.outcome='ACCEPTED' WHERE t.kind<>'CONFIRM'
)
SELECT event_id,item_id,holder,sum(held) AS held,sum(reserved) AS reserved,sum(held-reserved) AS available
FROM movement GROUP BY event_id,item_id,holder;
