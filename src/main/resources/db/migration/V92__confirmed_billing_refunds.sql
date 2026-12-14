CREATE TABLE billing_refund (
    id bigserial PRIMARY KEY,
    payment_id bigint NOT NULL REFERENCES billing_payment,
    amount numeric(16,2) NOT NULL CHECK (amount > 0),
    reference varchar(160) NOT NULL CHECK (btrim(reference) <> ''),
    verified_by bigint NOT NULL REFERENCES app_user,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX confirmed_billing_refund_reference ON billing_refund(lower(reference));
CREATE INDEX billing_refund_payment ON billing_refund(payment_id);
CREATE TRIGGER immutable_billing_refund BEFORE UPDATE OR DELETE ON billing_refund
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
