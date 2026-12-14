CREATE TABLE private_image (
    id uuid PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding,
    kind varchar(12) NOT NULL CHECK(kind IN ('PROFILE','QUOTE','EXPENSE','TASK','PAYMENT','ITEM')),target_id bigint NOT NULL,
    caption varchar(160) NOT NULL, uploaded_by bigint NOT NULL REFERENCES app_user,
    media_type varchar(20) NOT NULL CHECK(media_type IN ('image/png','image/jpeg')),
    width integer NOT NULL CHECK(width BETWEEN 1 AND 4096),height integer NOT NULL CHECK(height BETWEEN 1 AND 4096),
    content bytea NOT NULL CHECK(octet_length(content) BETWEEN 1 AND 3145728),sha256 char(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),removed_at timestamptz
);
CREATE INDEX private_image_scope ON private_image(event_id,kind,target_id,id);
