CREATE TABLE notice_preference (
    user_id bigint PRIMARY KEY REFERENCES app_user,email_enabled boolean NOT NULL DEFAULT false,quiet_start time,quiet_end time,
    CHECK((quiet_start IS NULL)=(quiet_end IS NULL)),CHECK(quiet_start<>quiet_end)
);
CREATE TABLE notice_delivery (
    id bigserial PRIMARY KEY,notice_id bigint NOT NULL UNIQUE REFERENCES user_notice,recipient bigint NOT NULL REFERENCES app_user,
    status varchar(16) NOT NULL DEFAULT 'QUEUED' CHECK(status IN ('QUEUED','SENDING','SENT','DEAD_LETTER','DISABLED')),
    attempts integer NOT NULL DEFAULT 0,next_attempt timestamptz NOT NULL DEFAULT now(),started_at timestamptz,finished_at timestamptz
);
CREATE INDEX notice_delivery_work ON notice_delivery(status,next_attempt);
CREATE FUNCTION enqueue_opted_in_notice() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO notice_delivery(notice_id,recipient)
    SELECT NEW.id,NEW.recipient FROM notice_preference p JOIN app_user u ON u.id=p.user_id AND u.enabled AND u.verified_at IS NOT NULL
    WHERE p.user_id=NEW.recipient AND p.email_enabled ON CONFLICT(notice_id) DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER notice_mail AFTER INSERT ON user_notice FOR EACH ROW EXECUTE FUNCTION enqueue_opted_in_notice();
