CREATE TABLE invitation_destination (
    event_id bigint NOT NULL,version integer NOT NULL,account_id bigint NOT NULL,published_by bigint NOT NULL REFERENCES app_user,
    encrypted_identifier bytea NOT NULL,nonce bytea NOT NULL CHECK(octet_length(nonce)=12),
    published_at timestamptz NOT NULL DEFAULT now(),PRIMARY KEY(event_id,version),
    FOREIGN KEY(event_id,version) REFERENCES invitation_revision(event_id,version),
    FOREIGN KEY(event_id,account_id) REFERENCES receiving_account(event_id,id)
);
