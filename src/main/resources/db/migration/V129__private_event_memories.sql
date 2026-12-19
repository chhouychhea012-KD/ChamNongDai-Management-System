-- Private media metadata; file bytes live outside public/static resources.
-- Access follows wedding.owner_id. uploaded_by is attribution, not a separate grant.
CREATE TABLE event_memory (
    id uuid PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding(id),
    uploaded_by bigint NOT NULL REFERENCES app_user(id),
    caption varchar(160) NOT NULL CHECK (length(trim(caption)) BETWEEN 1 AND 160),
    original_filename varchar(255) NOT NULL CHECK (length(original_filename) BETWEEN 1 AND 255),
    storage_key uuid NOT NULL UNIQUE,
    media_kind varchar(5) NOT NULL CHECK (media_kind IN ('PHOTO','VIDEO')),
    media_type varchar(20) NOT NULL,
    byte_size bigint NOT NULL CHECK (byte_size BETWEEN 1 AND 52428800),
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    removed_at timestamptz,
    CHECK ((media_kind='PHOTO' AND media_type IN ('image/jpeg','image/png') AND byte_size<=3145728)
        OR (media_kind='VIDEO' AND media_type IN ('video/mp4','video/webm'))),
    CHECK (removed_at IS NULL OR removed_at >= created_at)
);
CREATE INDEX event_memory_directory ON event_memory(event_id,created_at DESC,id) WHERE removed_at IS NULL;

CREATE FUNCTION guard_event_memory_metadata() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.removed_at IS NOT NULL OR NEW.version<>OLD.version+1 OR
       (NEW.id,NEW.event_id,NEW.uploaded_by,NEW.original_filename,NEW.storage_key,
        NEW.media_kind,NEW.media_type,NEW.byte_size,NEW.created_at)
       IS DISTINCT FROM
       (OLD.id,OLD.event_id,OLD.uploaded_by,OLD.original_filename,OLD.storage_key,
        OLD.media_kind,OLD.media_type,OLD.byte_size,OLD.created_at) THEN
        RAISE EXCEPTION 'Memory identity and file metadata are immutable; a current version is required';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER event_memory_metadata BEFORE UPDATE ON event_memory
    FOR EACH ROW EXECUTE FUNCTION guard_event_memory_metadata();
CREATE TRIGGER keep_event_memory_history BEFORE DELETE ON event_memory
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
