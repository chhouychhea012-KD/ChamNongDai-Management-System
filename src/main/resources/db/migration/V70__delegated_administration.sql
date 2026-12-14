CREATE TABLE admin_grant_change (
    id bigserial PRIMARY KEY, actor_id bigint NOT NULL REFERENCES app_user,
    user_id bigint NOT NULL REFERENCES app_user, permission varchar(32) NOT NULL
        CHECK (permission IN ('directory.export','audit.read','audit.export','account.profile','directory.contact')),
    granted boolean NOT NULL, reason varchar(240) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (actor_id<>user_id)
);
CREATE INDEX admin_grant_current ON admin_grant_change(user_id,permission,id DESC);
CREATE TRIGGER admin_grant_immutable BEFORE UPDATE OR DELETE ON admin_grant_change FOR EACH ROW EXECUTE FUNCTION deny_mutation();
