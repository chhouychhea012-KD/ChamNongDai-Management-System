CREATE TABLE profile_redaction (
    user_id bigint PRIMARY KEY REFERENCES app_user,
    reviewer bigint NOT NULL REFERENCES app_user,
    policy_version varchar(100) NOT NULL,
    redacted_at timestamptz NOT NULL DEFAULT now(),
    CHECK (user_id<>reviewer)
);
CREATE TRIGGER immutable_profile_redaction BEFORE UPDATE OR DELETE ON profile_redaction
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE FUNCTION protect_redacted_profile() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS(SELECT 1 FROM profile_redaction WHERE user_id=OLD.id) THEN
        RAISE EXCEPTION 'Closed profile has been redacted' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER keep_redacted_profile_closed BEFORE UPDATE ON app_user
    FOR EACH ROW EXECUTE FUNCTION protect_redacted_profile();
