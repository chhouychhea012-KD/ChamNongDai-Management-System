-- Online bank payments foundation (ABA PayWay, ACLEDA TOANCHET Pay).
-- Each celebration owner configures their own merchant account; secrets are stored AES-GCM encrypted.
-- A payment becomes PAID only through server-side verification (see OnlinePaymentService.settle).

ALTER TABLE gift_declaration ADD CONSTRAINT gift_declaration_event_id_id_key UNIQUE (event_id, id);

CREATE TABLE payment_provider_config (
    event_id bigint NOT NULL REFERENCES wedding(id),
    provider varchar(12) NOT NULL CHECK (provider IN ('ABA','ACLEDA')),
    merchant_id varchar(80),
    secret_nonce bytea,
    secret_cipher bytea,
    enabled boolean NOT NULL DEFAULT false,
    updated_by bigint NOT NULL REFERENCES app_user(id),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, provider),
    CHECK ((secret_nonce IS NULL) = (secret_cipher IS NULL)),
    CHECK (NOT enabled OR (merchant_id IS NOT NULL AND secret_cipher IS NOT NULL))
);

CREATE TABLE online_payment (
    id bigserial PRIMARY KEY,
    reference varchar(24) NOT NULL UNIQUE,
    event_id bigint NOT NULL REFERENCES wedding(id),
    declaration_id uuid NOT NULL,
    provider varchar(12) NOT NULL CHECK (provider IN ('ABA','ACLEDA')),
    currency varchar(3) NOT NULL CHECK (currency IN ('USD','KHR')),
    amount numeric(18,2) NOT NULL CHECK (amount > 0 AND (currency = 'USD' OR amount = trunc(amount))),
    status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','PROCESSING','PAID','FAILED','CANCELLED','EXPIRED')),
    provider_txn_id varchar(120),
    redirect_url varchar(1000),
    failure_reason varchar(240),
    gift_id bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    verified_at timestamptz,
    expires_at timestamptz,
    UNIQUE (event_id, id),
    FOREIGN KEY (event_id, declaration_id) REFERENCES gift_declaration(event_id, id),
    FOREIGN KEY (event_id, gift_id) REFERENCES gift(event_id, id),
    CHECK ((status = 'PAID') = (verified_at IS NOT NULL)),
    CHECK (status <> 'PAID' OR provider_txn_id IS NOT NULL)
);
CREATE UNIQUE INDEX online_payment_provider_txn ON online_payment(provider, provider_txn_id)
    WHERE provider_txn_id IS NOT NULL;
CREATE INDEX online_payment_event_status ON online_payment(event_id, status, created_at DESC);

CREATE FUNCTION guard_online_payment() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.id, NEW.reference, NEW.event_id, NEW.declaration_id, NEW.provider, NEW.currency, NEW.amount, NEW.created_at)
       IS DISTINCT FROM (OLD.id, OLD.reference, OLD.event_id, OLD.declaration_id, OLD.provider, OLD.currency, OLD.amount, OLD.created_at) THEN
        RAISE EXCEPTION 'An online payment cannot change its wedding, guest record, provider or amount';
    END IF;
    IF OLD.status IN ('PAID','FAILED','CANCELLED','EXPIRED') AND
       (NEW.status, NEW.provider_txn_id, NEW.verified_at) IS DISTINCT FROM (OLD.status, OLD.provider_txn_id, OLD.verified_at) THEN
        RAISE EXCEPTION 'This online payment is already final';
    END IF;
    IF OLD.gift_id IS NOT NULL AND NEW.gift_id IS DISTINCT FROM OLD.gift_id THEN
        RAISE EXCEPTION 'This online payment is already recorded as a gift';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER online_payment_guard BEFORE UPDATE ON online_payment
    FOR EACH ROW EXECUTE FUNCTION guard_online_payment();
CREATE TRIGGER online_payment_no_delete BEFORE DELETE ON online_payment
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE TABLE online_payment_event (
    id bigserial PRIMARY KEY,
    online_payment_id bigint NOT NULL REFERENCES online_payment(id),
    source varchar(16) NOT NULL CHECK (source IN ('CREATE','CALLBACK','STATUS_CHECK')),
    payload_hash char(64) NOT NULL,
    outcome varchar(16) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (online_payment_id, payload_hash)
);
CREATE TRIGGER online_payment_event_history BEFORE UPDATE OR DELETE ON online_payment_event
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
