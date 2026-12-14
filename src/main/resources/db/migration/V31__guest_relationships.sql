ALTER TABLE guest ADD COLUMN alternate_name varchar(160), ADD COLUMN address varchar(240),
    ADD COLUMN company varchar(120), ADD COLUMN guest_note varchar(500);
ALTER TABLE guest_group ADD COLUMN archived boolean NOT NULL DEFAULT false,
    ADD COLUMN description varchar(240);
CREATE TABLE guest_relationship(
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding,
    label varchar(100) NOT NULL, UNIQUE(event_id,id)
);
CREATE UNIQUE INDEX guest_relationship_label ON guest_relationship(event_id, lower(label));
ALTER TABLE guest ADD COLUMN relationship_id bigint,
    ADD FOREIGN KEY(event_id,relationship_id) REFERENCES guest_relationship(event_id,id);
