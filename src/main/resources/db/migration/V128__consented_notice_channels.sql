CREATE TABLE notice_subscription (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient bigint NOT NULL REFERENCES app_user,
    channel text NOT NULL CHECK (channel IN ('SMS','TELEGRAM')),
    provider_alias varchar(120) NOT NULL,
    consent_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz
);
CREATE UNIQUE INDEX active_notice_subscription ON notice_subscription(recipient,channel) WHERE revoked_at IS NULL;
CREATE UNIQUE INDEX active_notice_destination ON notice_subscription(channel,provider_alias) WHERE revoked_at IS NULL;

CREATE TABLE external_notice_delivery (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    notice_id bigint NOT NULL REFERENCES user_notice,
    subscription uuid NOT NULL REFERENCES notice_subscription,
    status text NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','PENDING','UNAVAILABLE','DELIVERED','FAILED','DISABLED')),
    next_attempt timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    UNIQUE(notice_id,subscription)
);
CREATE INDEX external_notice_due ON external_notice_delivery(next_attempt) WHERE status IN ('QUEUED','PENDING','UNAVAILABLE');
CREATE FUNCTION enqueue_subscribed_notice() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO external_notice_delivery(notice_id,subscription)
        SELECT NEW.id,id FROM notice_subscription WHERE recipient=NEW.recipient AND revoked_at IS NULL;
    RETURN NEW;
END $$;
CREATE TRIGGER enqueue_consented_channels AFTER INSERT ON user_notice
    FOR EACH ROW EXECUTE FUNCTION enqueue_subscribed_notice();
