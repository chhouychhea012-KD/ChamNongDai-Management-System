-- NULL retains the policy of versions published before feature entitlements were available.
ALTER TABLE plan_version ADD optional_features text[],
    ADD CHECK (optional_features IS NULL OR
        (array_position(optional_features,NULL) IS NULL AND
         optional_features <@ ARRAY['invitations','seating','planning','history']::text[]));

CREATE FUNCTION protect_plan_features() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.optional_features IS DISTINCT FROM OLD.optional_features AND
       (OLD.published_at IS NOT NULL OR OLD.retired_at IS NOT NULL) THEN
        RAISE EXCEPTION 'Published plan entitlements are immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER protect_plan_features BEFORE UPDATE OF optional_features ON plan_version
    FOR EACH ROW EXECUTE FUNCTION protect_plan_features();
