ALTER TABLE app_user ADD phone_verified_at timestamptz;
ALTER TABLE app_user ADD CHECK(phone_verified_at IS NULL OR (phone IS NOT NULL AND phone ~ '^\+[1-9][0-9]{7,14}$'));
CREATE UNIQUE INDEX one_verified_account_phone ON app_user(phone) WHERE phone_verified_at IS NOT NULL;
CREATE TABLE account_phone_change(
    id uuid PRIMARY KEY,user_id bigint NOT NULL REFERENCES app_user,session_key uuid NOT NULL REFERENCES account_session ON DELETE CASCADE,
    destination varchar(16),destination_key char(64) NOT NULL,verifier char(64),
    created_at timestamptz NOT NULL DEFAULT now(),expires_at timestamptz NOT NULL,
    state varchar(12) NOT NULL CHECK(state IN ('DISPATCH','PENDING','FAILED','SUPERSEDED','LOCKED','USED')),
    failures integer NOT NULL DEFAULT 0 CHECK(failures BETWEEN 0 AND 5),
    CHECK((state IN ('DISPATCH','PENDING'))=(destination IS NOT NULL)),
    CHECK((destination IS NULL)=(verifier IS NULL))
);
CREATE INDEX phone_change_actor ON account_phone_change(user_id,created_at);
CREATE INDEX phone_change_destination ON account_phone_change(destination_key,created_at);
CREATE UNIQUE INDEX one_active_phone_change ON account_phone_change(user_id) WHERE state IN ('DISPATCH','PENDING');
