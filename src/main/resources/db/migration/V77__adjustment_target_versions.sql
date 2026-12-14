-- Pending requests created before this migration have no provable target version.
-- Their requester can replace them, or a reviewer can reject them.
ALTER TABLE adjustment
    ADD COLUMN target_gift_version integer,
    ADD COLUMN target_posting bigint,
    ADD COLUMN target_net numeric(18,2),
    ADD COLUMN replaces_id bigint UNIQUE REFERENCES adjustment(id),
    ADD COLUMN withdrawn_by bigint REFERENCES app_user(id),
    ADD COLUMN evidence_note varchar(500),
    ADD COLUMN evidence_image uuid REFERENCES private_image(id);
CREATE INDEX adjustment_evidence_image ON adjustment(evidence_image) WHERE evidence_image IS NOT NULL;

CREATE VIEW adjustment_target AS
SELECT p.id AS payment_id,p.event_id,p.gift_id,
    coalesce((SELECT max(r.version) FROM gift_receipt r WHERE r.gift_id=p.gift_id),0) AS gift_version,
    coalesce(l.posting,0) AS posting,coalesce(l.net,0) AS net
FROM payment p
LEFT JOIN LATERAL (SELECT max(e.id) AS posting,sum(e.amount) AS net
    FROM ledger_entry e WHERE e.payment_id=p.id) l ON true;

CREATE FUNCTION freeze_adjustment_target() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='INSERT' THEN
        SELECT t.gift_version,t.posting,t.net INTO STRICT NEW.target_gift_version,NEW.target_posting,NEW.target_net
        FROM adjustment_target t WHERE t.event_id=NEW.event_id AND t.payment_id=NEW.payment_id;
        IF NEW.evidence_image IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM private_image i WHERE i.id=NEW.evidence_image AND i.event_id=NEW.event_id
            AND i.kind='PAYMENT' AND i.target_id=NEW.payment_id AND i.removed_at IS NULL) THEN
            RAISE EXCEPTION 'Adjustment evidence must belong to this payment';
        END IF;
        IF NEW.replaces_id IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM adjustment a WHERE a.id=NEW.replaces_id AND a.event_id=NEW.event_id
            AND a.payment_id=NEW.payment_id AND a.requested_by=NEW.requested_by
            AND a.withdrawn_by=NEW.requested_by AND a.status='CANCELLED') THEN
            RAISE EXCEPTION 'Only a withdrawn request on the same payment may be revised';
        END IF;
    ELSIF ROW(NEW.event_id,NEW.payment_id,NEW.kind,NEW.delta,NEW.reason,NEW.requested_by,NEW.refund_shift_id,
              NEW.request_key,NEW.target_gift_version,NEW.target_posting,NEW.target_net,NEW.replaces_id,NEW.evidence_note,NEW.evidence_image)
       IS DISTINCT FROM ROW(OLD.event_id,OLD.payment_id,OLD.kind,OLD.delta,OLD.reason,OLD.requested_by,OLD.refund_shift_id,
              OLD.request_key,OLD.target_gift_version,OLD.target_posting,OLD.target_net,OLD.replaces_id,OLD.evidence_note,OLD.evidence_image) THEN
        RAISE EXCEPTION 'Adjustment proposal and target history are immutable';
    ELSIF OLD.decided_at IS NOT NULL AND ROW(NEW.reviewed_by,NEW.withdrawn_by,NEW.decision_reason,NEW.decided_at)
                IS DISTINCT FROM ROW(OLD.reviewed_by,OLD.withdrawn_by,OLD.decision_reason,OLD.decided_at) THEN
        RAISE EXCEPTION 'Adjustment decision history is immutable';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER adjustment_proposal_immutable BEFORE INSERT OR UPDATE ON adjustment
FOR EACH ROW EXECUTE FUNCTION freeze_adjustment_target();
