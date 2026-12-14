ALTER TABLE personal_invitation ADD COLUMN checkin_digest char(64);
CREATE UNIQUE INDEX personal_checkin_token ON personal_invitation(checkin_digest) WHERE checkin_digest IS NOT NULL;
