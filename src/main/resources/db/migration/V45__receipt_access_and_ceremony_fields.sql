CREATE TABLE receipt_share (
    event_id bigint NOT NULL, gift_id bigint NOT NULL,receipt_id bigint NOT NULL REFERENCES gift_receipt,
    digest char(64) NOT NULL UNIQUE,expires_at timestamptz NOT NULL,issued_by bigint NOT NULL REFERENCES app_user,
    revoked_at timestamptz,PRIMARY KEY(event_id,gift_id),FOREIGN KEY(event_id,gift_id) REFERENCES gift(event_id,id)
);
CREATE TABLE ceremony_field (
    id bigserial PRIMARY KEY,ceremony_code varchar(32) NOT NULL REFERENCES ceremony_type,code varchar(32) NOT NULL,
    label varchar(100) NOT NULL,kind varchar(10) NOT NULL CHECK(kind IN ('TEXT','DATE','NUMBER','CHOICE')),
    choices varchar(500),position integer NOT NULL CHECK(position>=0),active boolean NOT NULL DEFAULT true,UNIQUE(ceremony_code,code)
);
CREATE TABLE ceremony_field_value (
    event_id bigint NOT NULL REFERENCES wedding,field_id bigint NOT NULL REFERENCES ceremony_field,
    value varchar(240) NOT NULL,PRIMARY KEY(event_id,field_id)
);
CREATE TABLE event_item_category (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,name varchar(80) NOT NULL,
    active boolean NOT NULL DEFAULT true,UNIQUE(event_id,name)
);
