ALTER TABLE personal_invitation ADD COLUMN acknowledged_at timestamptz;
CREATE TABLE invitation_draft_image (
    event_id bigint NOT NULL REFERENCES invitation_draft, image_id uuid NOT NULL REFERENCES private_image,
    position smallint NOT NULL CHECK(position BETWEEN 1 AND 6), consent varchar(240) NOT NULL,
    PRIMARY KEY(event_id,image_id), UNIQUE(event_id,position)
);
CREATE TABLE invitation_revision_image (
    event_id bigint NOT NULL, version int NOT NULL, image_id uuid NOT NULL REFERENCES private_image,
    caption varchar(160) NOT NULL, position smallint NOT NULL CHECK(position BETWEEN 1 AND 6),
    consent varchar(240) NOT NULL, approved_by bigint NOT NULL REFERENCES app_user,
    PRIMARY KEY(event_id,version,image_id), UNIQUE(event_id,version,position),
    FOREIGN KEY(event_id,version) REFERENCES invitation_revision(event_id,version)
);
CREATE TRIGGER invitation_revision_image_immutable BEFORE UPDATE OR DELETE ON invitation_revision_image FOR EACH ROW EXECUTE FUNCTION deny_mutation();
