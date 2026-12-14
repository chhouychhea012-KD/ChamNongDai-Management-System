CREATE TABLE bank_qr_asset(
    id uuid PRIMARY KEY,event_id bigint NOT NULL,account_id bigint NOT NULL,uploaded_by bigint NOT NULL REFERENCES app_user,
    media_type text NOT NULL,nonce bytea NOT NULL CHECK(octet_length(nonce)=12),content bytea NOT NULL CHECK(octet_length(content)<=3145744),
    payload_hash char(64) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),UNIQUE(event_id,id),
    FOREIGN KEY(event_id,account_id) REFERENCES receiving_account(event_id,id)
);
CREATE TRIGGER bank_qr_asset_immutable BEFORE UPDATE OR DELETE ON bank_qr_asset FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE bank_qr_decision(
    asset_id uuid PRIMARY KEY REFERENCES bank_qr_asset,reviewer bigint NOT NULL REFERENCES app_user,
    approved boolean NOT NULL,reason varchar(300) NOT NULL,decided_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER bank_qr_decision_immutable BEFORE UPDATE OR DELETE ON bank_qr_decision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE bank_qr_publication(
    event_id bigint NOT NULL,version integer NOT NULL,asset_id uuid NOT NULL,published_by bigint NOT NULL REFERENCES app_user,
    published_at timestamptz NOT NULL DEFAULT now(),PRIMARY KEY(event_id,version),FOREIGN KEY(event_id,asset_id) REFERENCES bank_qr_asset(event_id,id)
);
