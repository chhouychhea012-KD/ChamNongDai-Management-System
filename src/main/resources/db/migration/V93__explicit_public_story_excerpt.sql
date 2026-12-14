ALTER TABLE invitation_draft ADD public_story varchar(1200);
ALTER TABLE invitation_page ADD public_story varchar(1200);
ALTER TABLE invitation_revision ADD public_story varchar(1200);
CREATE OR REPLACE FUNCTION record_invitation_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO invitation_revision(event_id,version,heading,message,venue,scheduled,deadline,theme,hosts,start_time,accent,public_story)
    VALUES(NEW.event_id,NEW.version,NEW.heading,NEW.message,NEW.venue,NEW.scheduled,NEW.deadline,NEW.theme,NEW.hosts,NEW.start_time,NEW.accent,NEW.public_story);
    RETURN NEW;
END $$;
