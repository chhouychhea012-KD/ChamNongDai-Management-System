ALTER TABLE guest_group ADD COLUMN name_km varchar(120), ADD COLUMN side varchar(10) CHECK(side IN ('BRIDE','GROOM','SHARED')),
    ADD COLUMN display_order integer NOT NULL DEFAULT 0 CHECK(display_order BETWEEN 0 AND 10000);
ALTER TABLE gift ADD COLUMN guest_group_at_receipt varchar(120);
-- Earlier receipts retain NULL because the group at the time of recording cannot be recovered.
CREATE FUNCTION snapshot_guest_group() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT gg.name INTO NEW.guest_group_at_receipt FROM guest g LEFT JOIN guest_group gg ON gg.id=g.group_id AND gg.event_id=g.event_id
        WHERE g.id=NEW.guest_id AND g.event_id=NEW.event_id;
    RETURN NEW;
END $$;
CREATE TRIGGER gift_group_snapshot BEFORE INSERT ON gift FOR EACH ROW EXECUTE FUNCTION snapshot_guest_group();

ALTER TABLE guest ADD COLUMN invitation_email varchar(254), ADD COLUMN invitation_consent_at timestamptz,
    ADD COLUMN invitation_consent_source varchar(200),
    ADD CHECK ((invitation_consent_at IS NULL AND invitation_consent_source IS NULL) OR
               (invitation_consent_at IS NOT NULL AND invitation_consent_source IS NOT NULL AND invitation_email IS NOT NULL));
CREATE TABLE invitation_delivery (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL, guest_id bigint NOT NULL, actor_id bigint NOT NULL REFERENCES app_user,
    request_key uuid NOT NULL, kind varchar(12) NOT NULL CHECK(kind IN ('INVITE','REMINDER')),
    status varchar(16) NOT NULL DEFAULT 'ATTEMPTING' CHECK(status IN ('ATTEMPTING','SUBMITTED','UNKNOWN','DEMO_MAILBOX')),
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz,
    FOREIGN KEY(event_id,guest_id) REFERENCES guest(event_id,id), UNIQUE(event_id,actor_id,request_key)
);
CREATE INDEX invitation_delivery_guest ON invitation_delivery(event_id,guest_id,id DESC);
