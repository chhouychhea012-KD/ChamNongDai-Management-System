ALTER TABLE guest_import_row ADD COLUMN group_id bigint;
ALTER TABLE invitation_page ADD COLUMN theme varchar(12) NOT NULL DEFAULT 'CLASSIC' CHECK(theme IN ('CLASSIC','GARDEN'));
CREATE TABLE invitation_draft (
    event_id bigint PRIMARY KEY REFERENCES wedding, heading varchar(160) NOT NULL, message varchar(1500) NOT NULL,
    venue varchar(240) NOT NULL, scheduled date NOT NULL, deadline date NOT NULL CHECK(deadline<=scheduled),
    theme varchar(12) NOT NULL CHECK(theme IN ('CLASSIC','GARDEN'))
);
CREATE TABLE invitation_revision (
    event_id bigint NOT NULL REFERENCES wedding, version int NOT NULL, heading varchar(160) NOT NULL, message varchar(1500) NOT NULL,
    venue varchar(240) NOT NULL, scheduled date NOT NULL, deadline date NOT NULL, theme varchar(12) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(event_id,version)
);
INSERT INTO invitation_revision(event_id,version,heading,message,venue,scheduled,deadline,theme)
SELECT event_id,version,heading,message,venue,scheduled,deadline,theme FROM invitation_page;
CREATE FUNCTION record_invitation_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO invitation_revision(event_id,version,heading,message,venue,scheduled,deadline,theme)
        VALUES(NEW.event_id,NEW.version,NEW.heading,NEW.message,NEW.venue,NEW.scheduled,NEW.deadline,NEW.theme);
    RETURN NEW;
END $$;
CREATE TRIGGER invitation_version_created AFTER INSERT OR UPDATE OF version ON invitation_page
FOR EACH ROW EXECUTE FUNCTION record_invitation_revision();
CREATE TRIGGER invitation_revision_immutable BEFORE UPDATE OR DELETE ON invitation_revision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
