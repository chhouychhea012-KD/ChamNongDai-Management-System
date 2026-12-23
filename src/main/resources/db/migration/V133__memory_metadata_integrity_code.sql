-- Classify immutable-memory trigger failures as integrity violations so JDBC
-- callers receive DataIntegrityViolationException instead of an uncategorized
-- SQL exception.
CREATE OR REPLACE FUNCTION guard_event_memory_metadata() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.removed_at IS NOT NULL OR NEW.version<>OLD.version+1 OR
       (NEW.id,NEW.event_id,NEW.uploaded_by,NEW.original_filename,NEW.storage_key,
        NEW.media_kind,NEW.media_type,NEW.byte_size,NEW.created_at)
       IS DISTINCT FROM
       (OLD.id,OLD.event_id,OLD.uploaded_by,OLD.original_filename,OLD.storage_key,
        OLD.media_kind,OLD.media_type,OLD.byte_size,OLD.created_at) THEN
        RAISE EXCEPTION 'Memory identity and file metadata are immutable; a current version is required'
            USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
