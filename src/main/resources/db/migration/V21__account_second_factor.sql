ALTER TABLE app_user ADD COLUMN mfa_secret bytea, ADD COLUMN mfa_last_step bigint;
ALTER TABLE account_session ADD COLUMN second_factor_at timestamptz;
CREATE TABLE mfa_recovery (
 user_id bigint NOT NULL REFERENCES app_user(id), digest char(64) NOT NULL,
 used_at timestamptz, PRIMARY KEY(user_id,digest)
);

