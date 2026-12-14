ALTER TABLE app_user ADD COLUMN avatar_png bytea, ADD COLUMN lifecycle varchar(16) NOT NULL DEFAULT 'ACTIVE'
 CHECK(lifecycle IN ('PENDING','ACTIVE','SUSPENDED','DEACTIVATED'));
UPDATE app_user SET lifecycle='SUSPENDED' WHERE NOT enabled;
ALTER TABLE account_token DROP CONSTRAINT account_token_purpose_check;
ALTER TABLE account_token ADD CHECK(purpose IN ('VERIFY','RESET','SETUP','EMAIL_CHANGE')), ADD COLUMN destination varchar(254);
CREATE TABLE platform_setting_history (
 id bigserial PRIMARY KEY,setting_key varchar(40) NOT NULL,setting_value varchar(250),actor_id bigint NOT NULL REFERENCES app_user,
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX setting_latest ON platform_setting_history(setting_key,id DESC);
CREATE TRIGGER setting_history_immutable BEFORE UPDATE OR DELETE ON platform_setting_history FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE VIEW platform_schema_health AS
SELECT version,installed_on FROM flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1;
ALTER TABLE account_session ADD COLUMN last_seen timestamptz NOT NULL DEFAULT now();
