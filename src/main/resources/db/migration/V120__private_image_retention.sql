-- Run only as the retention operator. Ordinary runtime connections cannot erase stored evidence.
CREATE TABLE private_image_purge (
    image_id uuid PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding,
    policy_version varchar(100) NOT NULL,
    performed_by text NOT NULL DEFAULT session_user,
    performed_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER keep_private_image_purge BEFORE UPDATE OR DELETE ON private_image_purge
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();

CREATE FUNCTION purge_removed_private_image(candidate uuid, holding_days integer, policy text)
RETURNS boolean LANGUAGE plpgsql AS $$
DECLARE
    scoped_event bigint;
BEGIN
    IF candidate IS NULL OR holding_days IS NULL OR holding_days < 0 OR
       policy IS NULL OR length(trim(policy)) NOT BETWEEN 1 AND 100 THEN
        RAISE EXCEPTION 'An image, holding period and approved policy version are required';
    END IF;
    DELETE FROM private_image i WHERE i.id=candidate AND i.kind IN ('PROFILE','TASK')
      AND i.removed_at IS NOT NULL AND i.removed_at<=now()-make_interval(days=>holding_days)
      AND NOT EXISTS(SELECT 1 FROM wedding w WHERE w.cover_image=i.id)
      AND NOT EXISTS(SELECT 1 FROM invitation_draft_image d WHERE d.image_id=i.id)
      AND NOT EXISTS(SELECT 1 FROM invitation_revision_image r WHERE r.image_id=i.id)
      AND NOT EXISTS(SELECT 1 FROM adjustment a WHERE a.evidence_image=i.id)
    RETURNING i.event_id INTO scoped_event;
    IF scoped_event IS NULL THEN RETURN false; END IF;
    INSERT INTO private_image_purge(image_id,event_id,policy_version)
        VALUES(candidate,scoped_event,trim(policy));
    RETURN true;
END $$;
REVOKE ALL ON FUNCTION purge_removed_private_image(uuid,integer,text) FROM PUBLIC;
