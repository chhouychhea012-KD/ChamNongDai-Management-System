ALTER TABLE ceremony_type ADD COLUMN host_label_en varchar(100), ADD COLUMN host_label_km varchar(100),
    ADD COLUMN show_seating boolean NOT NULL DEFAULT true, ADD COLUMN show_invitations boolean NOT NULL DEFAULT true;
ALTER TABLE ceremony_field ADD COLUMN required_at_activation boolean NOT NULL DEFAULT false;
ALTER TABLE wedding ADD COLUMN host_label_en varchar(100), ADD COLUMN host_label_km varchar(100),
    ADD COLUMN show_seating boolean NOT NULL DEFAULT true, ADD COLUMN show_invitations boolean NOT NULL DEFAULT true;
CREATE TABLE event_required_field (
    event_id bigint NOT NULL REFERENCES wedding, field_id bigint NOT NULL REFERENCES ceremony_field,
    PRIMARY KEY(event_id,field_id)
);

CREATE FUNCTION copy_event_type_options() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT host_label_en,host_label_km,show_seating,show_invitations
    INTO STRICT NEW.host_label_en,NEW.host_label_km,NEW.show_seating,NEW.show_invitations
    FROM ceremony_type WHERE code=NEW.ceremony_code;
    RETURN NEW;
END $$;
CREATE TRIGGER wedding_type_options BEFORE INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION copy_event_type_options();
CREATE FUNCTION copy_event_required_fields() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO event_required_field(event_id,field_id)
        SELECT NEW.id,id FROM ceremony_field WHERE ceremony_code=NEW.ceremony_code AND active AND required_at_activation;
    RETURN NEW;
END $$;
CREATE TRIGGER wedding_required_fields AFTER INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION copy_event_required_fields();
