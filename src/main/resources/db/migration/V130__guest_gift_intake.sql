-- Guest QR recording. A guest declaration is NOT a payment: it waits in a review queue
-- until staff record the real gift through the existing gift/payment workflow.
-- Existing rows and constraints are untouched; gift.giver_kind is nullable for old gifts.

CREATE TABLE gift_intake_link (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding(id),
    token_digest char(64) NOT NULL UNIQUE,
    created_by bigint NOT NULL REFERENCES app_user(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz,
    revoked_by bigint REFERENCES app_user(id),
    UNIQUE (event_id, id),
    CHECK (revoked_at IS NULL OR revoked_at >= created_at),
    CHECK ((revoked_at IS NULL) = (revoked_by IS NULL))
);
CREATE UNIQUE INDEX gift_intake_one_active ON gift_intake_link(event_id) WHERE revoked_at IS NULL;
CREATE TRIGGER gift_intake_link_history BEFORE DELETE ON gift_intake_link
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE TABLE gift_declaration (
    id uuid PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding(id),
    link_id bigint NOT NULL,
    request_key uuid NOT NULL,
    guest_name varchar(160) NOT NULL CHECK (length(trim(guest_name)) > 0),
    phone varchar(40),
    giver_kind varchar(6) NOT NULL CHECK (giver_kind IN ('NEW','RETURN')),
    currency varchar(3) NOT NULL CHECK (currency IN ('USD','KHR')),
    amount numeric(18,2) NOT NULL CHECK (amount > 0 AND (currency = 'USD' OR amount = trunc(amount))),
    message varchar(300),
    status varchar(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','RECORDED','REJECTED')),
    gift_id bigint,
    reviewed_by bigint REFERENCES app_user(id),
    reviewed_at timestamptz,
    decision_note varchar(300),
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (event_id, link_id) REFERENCES gift_intake_link(event_id, id),
    FOREIGN KEY (event_id, gift_id) REFERENCES gift(event_id, id),
    UNIQUE (event_id, request_key),
    CHECK ((status = 'RECORDED') = (gift_id IS NOT NULL)),
    CHECK ((status = 'PENDING') = (reviewed_by IS NULL))
);
CREATE UNIQUE INDEX gift_declaration_one_gift ON gift_declaration(gift_id) WHERE gift_id IS NOT NULL;
CREATE INDEX gift_declaration_queue ON gift_declaration(event_id, status, created_at DESC);

CREATE FUNCTION guard_gift_declaration() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status <> 'PENDING' OR
       (NEW.id,NEW.event_id,NEW.link_id,NEW.request_key,NEW.guest_name,NEW.phone,NEW.giver_kind,
        NEW.currency,NEW.amount,NEW.message,NEW.created_at)
       IS DISTINCT FROM
       (OLD.id,OLD.event_id,OLD.link_id,OLD.request_key,OLD.guest_name,OLD.phone,OLD.giver_kind,
        OLD.currency,OLD.amount,OLD.message,OLD.created_at) THEN
        RAISE EXCEPTION 'A guest declaration is immutable; only a pending one can be reviewed';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER gift_declaration_guard BEFORE UPDATE ON gift_declaration
    FOR EACH ROW EXECUTE FUNCTION guard_gift_declaration();
CREATE TRIGGER gift_declaration_history BEFORE DELETE ON gift_declaration
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();

ALTER TABLE gift ADD COLUMN giver_kind varchar(6) CHECK (giver_kind IN ('NEW','RETURN'));
