CREATE TABLE event_read_permission (
    code varchar(48) PRIMARY KEY, label varchar(120) NOT NULL
);
INSERT INTO event_read_permission VALUES
    ('gift.read.all','Read all gifts and their receipt history'),
    ('report.read','Read the event financial report'),
    ('report.export','Download the event financial report');
CREATE TABLE event_read_role (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, name varchar(80) NOT NULL,
    description varchar(240), active boolean NOT NULL DEFAULT true, UNIQUE(event_id,id), UNIQUE(event_id,name)
);
CREATE TABLE event_read_grant (
    role_id bigint NOT NULL REFERENCES event_read_role, permission varchar(48) NOT NULL REFERENCES event_read_permission,
    PRIMARY KEY(role_id,permission)
);
CREATE TABLE event_read_assignment (
    event_id bigint NOT NULL, user_id bigint NOT NULL, role_id bigint NOT NULL,
    PRIMARY KEY(event_id,user_id), FOREIGN KEY(event_id,user_id) REFERENCES event_member ON DELETE CASCADE,
    FOREIGN KEY(event_id,role_id) REFERENCES event_read_role(event_id,id)
);
CREATE FUNCTION reset_delegated_role() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.role<>NEW.role THEN DELETE FROM event_read_assignment WHERE event_id=OLD.event_id AND user_id=OLD.user_id; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER remove_superseded_grants AFTER UPDATE OF role ON event_member FOR EACH ROW EXECUTE FUNCTION reset_delegated_role();
