CREATE TABLE workspace_brand_profile (
    workspace_id bigint PRIMARY KEY REFERENCES workspace,
    brand_name varchar(160), business_note varchar(400),
    logo bytea, media_type varchar(20),
    CHECK ((logo IS NULL)=(media_type IS NULL)),
    CHECK (media_type IN ('image/jpeg','image/png'))
);
