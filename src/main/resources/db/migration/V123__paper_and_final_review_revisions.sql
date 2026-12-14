ALTER TABLE review_change_request DROP CONSTRAINT review_change_request_kind_check;
ALTER TABLE review_change_request ADD CHECK(kind IN ('PAYMENT','CORRECTION','VOID','REFUND','AMENDMENT','HANDOVER','RECOVERY','BUDGET','EXPENSE','IDENTITY','ACTIVATION','PAPER','FINALIZATION'));
ALTER TABLE paper_intake ADD COLUMN replaces_id bigint UNIQUE REFERENCES paper_intake(id);
ALTER TABLE paper_intake DROP CONSTRAINT paper_intake_event_id_paper_code_key;
CREATE UNIQUE INDEX paper_live_reference ON paper_intake(event_id,paper_code) WHERE state<>'REJECTED';
CREATE INDEX paper_reference_version ON paper_intake(event_id,paper_code,id);
CREATE FUNCTION validate_revised_paper() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.replaces_id IS NOT NULL AND NOT EXISTS(
      SELECT 1 FROM paper_intake p JOIN review_change_request c ON c.event_id=p.event_id AND c.kind='PAPER' AND c.original_id=p.id
      WHERE p.id=NEW.replaces_id AND p.state='REJECTED' AND p.transcriber=NEW.transcriber AND c.maker=NEW.transcriber
      AND p.event_id=NEW.event_id AND p.paper_code=NEW.paper_code) THEN
    RAISE EXCEPTION 'Revised paper requires the returned original reference and transcriber';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER verify_paper_revision BEFORE INSERT ON paper_intake FOR EACH ROW EXECUTE FUNCTION validate_revised_paper();
CREATE FUNCTION preserve_paper_evidence() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF ROW(OLD.event_id,OLD.paper_code,OLD.guest_id,OLD.usd,OLD.khr,OLD.item,OLD.recorded_fx,OLD.transcriber,
          OLD.request_key,OLD.created_at,OLD.replaces_id) IS DISTINCT FROM
     ROW(NEW.event_id,NEW.paper_code,NEW.guest_id,NEW.usd,NEW.khr,NEW.item,NEW.recorded_fx,NEW.transcriber,
          NEW.request_key,NEW.created_at,NEW.replaces_id) OR
     (OLD.state IN ('POSTED','REJECTED','DUPLICATE') AND NEW IS DISTINCT FROM OLD) THEN
    RAISE EXCEPTION 'Paper evidence and resolved versions are immutable';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER keep_paper_evidence BEFORE UPDATE ON paper_intake FOR EACH ROW EXECUTE FUNCTION preserve_paper_evidence();
