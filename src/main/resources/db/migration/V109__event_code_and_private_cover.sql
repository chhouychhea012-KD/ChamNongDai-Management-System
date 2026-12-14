ALTER TABLE wedding ADD COLUMN event_code text GENERATED ALWAYS AS ('CND-' || id::text) STORED;
ALTER TABLE wedding ADD CONSTRAINT wedding_event_code_unique UNIQUE(event_code);
ALTER TABLE wedding ADD COLUMN cover_image uuid REFERENCES private_image(id);
