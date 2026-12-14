CREATE TABLE currency_definition (
    code varchar(3) PRIMARY KEY,symbol varchar(8) NOT NULL,decimal_places smallint NOT NULL,active boolean NOT NULL DEFAULT true
);
INSERT INTO currency_definition VALUES ('USD','$',2,true),('KHR','៛',0,true);
ALTER TABLE wedding ADD COLUMN accept_usd boolean NOT NULL DEFAULT true,
    ADD COLUMN accept_khr boolean NOT NULL DEFAULT true,ADD CHECK(accept_usd OR accept_khr),
    ADD COLUMN base_currency varchar(3) NOT NULL DEFAULT 'USD' REFERENCES currency_definition,
    ADD COLUMN event_locale varchar(2) NOT NULL DEFAULT 'en' CHECK(event_locale IN ('en','km')),
    ADD COLUMN scheduled_stations boolean NOT NULL DEFAULT false,
    ADD COLUMN ceremony_start timestamptz,ADD COLUMN ceremony_end timestamptz,
    ADD COLUMN venue_address varchar(300),ADD COLUMN expected_people integer CHECK(expected_people>=0),
    ADD CHECK(ceremony_end IS NULL OR (ceremony_start IS NOT NULL AND ceremony_end>ceremony_start));
CREATE FUNCTION require_event_currency() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS(SELECT 1 FROM wedding WHERE id=NEW.event_id AND
        ((NEW.currency='USD' AND accept_usd) OR (NEW.currency='KHR' AND accept_khr))) THEN
        RAISE EXCEPTION 'Currency is not accepted for this event' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER check_capture_currency BEFORE INSERT ON payment FOR EACH ROW EXECUTE FUNCTION require_event_currency();
