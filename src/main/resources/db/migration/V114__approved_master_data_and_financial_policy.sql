CREATE TABLE master_preset (
    kind varchar(14) NOT NULL CHECK(kind IN ('GROUP','RELATION','ITEM','EXPENSE','METHOD','CURRENCY')),
    code varchar(32) NOT NULL CHECK(code ~ '^[A-Z][A-Z0-9_]{0,31}$'),
    name_en varchar(80) NOT NULL, name_km varchar(80) NOT NULL,
    active boolean NOT NULL DEFAULT true, sort_order integer NOT NULL DEFAULT 100, PRIMARY KEY(kind,code)
);
INSERT INTO master_preset(kind,code,name_en,name_km) VALUES
('GROUP','FAMILY','Family','គ្រួសារ'),('GROUP','RELATIVES','Relatives','សាច់ញាតិ'),('GROUP','FRIENDS','Friends','មិត្តភក្តិ'),
('GROUP','UNIVERSITY','University','សាកលវិទ្យាល័យ'),('GROUP','COLLEAGUES','Colleagues','មិត្តរួមការងារ'),('GROUP','PARTNERS','Partners','ដៃគូ'),
('GROUP','NEIGHBORS','Neighbors','អ្នកជិតខាង'),('GROUP','VIP','VIP','ភ្ញៀវកិត្តិយស'),('GROUP','PARENTS','Parents'' guests','ភ្ញៀវរបស់ឪពុកម្តាយ'),('GROUP','OTHER','Other','ផ្សេងៗ'),
('RELATION','FRIEND','Friend','មិត្តភក្តិ'),('RELATION','RELATIVE','Relative','សាច់ញាតិ'),
('ITEM','OTHER','Other','ផ្សេងទៀត'),('ITEM','GOLD','Gold','មាស'),('ITEM','JEWELRY','Jewelry','គ្រឿងអលង្ការ'),('ITEM','HOUSEHOLD','Household','សម្ភារៈគ្រួសារ'),
('EXPENSE','VENUE','Venue','ទីតាំង'),('EXPENSE','CATERING','Catering','ម្ហូបអាហារ'),('EXPENSE','DECOR','Decorations','ការតុបតែង'),
('METHOD','CASH','Cash','សាច់ប្រាក់'),('METHOD','BANK','Bank transfer','ផ្ទេរប្រាក់តាមធនាគារ'),('METHOD','QR','QR transfer','ផ្ទេរប្រាក់តាម QR'),
('CURRENCY','USD','US dollar','ដុល្លារអាមេរិក'),('CURRENCY','KHR','Cambodian riel','រៀលខ្មែរ');
UPDATE master_preset SET sort_order=array_position(ARRAY['FAMILY','RELATIVES','FRIENDS','UNIVERSITY','COLLEAGUES','PARTNERS','NEIGHBORS','VIP','PARENTS','OTHER'],code)
WHERE kind='GROUP';
CREATE TABLE master_preset_revision (
    id bigserial PRIMARY KEY, kind varchar(14) NOT NULL,code varchar(32) NOT NULL,
    before_value jsonb,after_value jsonb NOT NULL,actor bigint NOT NULL REFERENCES app_user,
    effective_at timestamptz NOT NULL DEFAULT now(),FOREIGN KEY(kind,code) REFERENCES master_preset
);
CREATE TRIGGER preserve_master_revision BEFORE UPDATE OR DELETE ON master_preset_revision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
ALTER TABLE guest_group ADD master_code varchar(32),ADD UNIQUE(event_id,master_code);
ALTER TABLE guest_relationship ADD name_km varchar(80), ADD master_code varchar(32),ADD UNIQUE(event_id,master_code);
ALTER TABLE planning_category ADD name_km varchar(80),ADD master_code varchar(32),ADD UNIQUE(event_id,master_code);
ALTER TABLE event_item_category ADD master_code varchar(32),ADD UNIQUE(event_id,master_code);
CREATE OR REPLACE FUNCTION seed_inventory_categories(target bigint) RETURNS void LANGUAGE sql AS $$
    INSERT INTO event_item_category(event_id,name,khmer_name,fallback,master_code)
    SELECT target,name_en,name_km,(code='OTHER'),code FROM master_preset WHERE kind='ITEM' AND active
    ON CONFLICT(event_id,name) DO NOTHING
$$;
CREATE TABLE event_financial_preset (
    event_id bigint NOT NULL REFERENCES wedding, kind varchar(14) NOT NULL CHECK(kind IN ('METHOD','CURRENCY')),
    code varchar(32) NOT NULL, PRIMARY KEY(event_id,kind,code),FOREIGN KEY(kind,code) REFERENCES master_preset
);
INSERT INTO event_financial_preset SELECT w.id,m.kind,m.code FROM wedding w CROSS JOIN master_preset m WHERE m.kind IN ('METHOD','CURRENCY');
CREATE FUNCTION snapshot_event_financial_preset() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO event_financial_preset SELECT NEW.id,kind,code FROM master_preset WHERE active AND kind IN ('METHOD','CURRENCY');
    RETURN NEW;
END $$;
CREATE TRIGGER snapshot_event_financial_preset AFTER INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION snapshot_event_financial_preset();
CREATE FUNCTION initial_event_currencies() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM code FROM master_preset WHERE kind IN ('CURRENCY','METHOD') ORDER BY kind,code FOR SHARE;
    NEW.accept_usd:=NEW.accept_usd AND (SELECT active FROM master_preset WHERE kind='CURRENCY' AND code='USD');
    NEW.accept_khr:=NEW.accept_khr AND (SELECT active FROM master_preset WHERE kind='CURRENCY' AND code='KHR');
    IF NEW.base_currency='USD' AND NOT NEW.accept_usd THEN NEW.base_currency:='KHR'; END IF;
    IF NEW.base_currency='KHR' AND NOT NEW.accept_khr THEN NEW.base_currency:='USD'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER initial_event_currencies BEFORE INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION initial_event_currencies();
CREATE FUNCTION offered_payment_method() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS(SELECT 1 FROM event_financial_preset WHERE event_id=NEW.event_id AND kind='METHOD' AND code=NEW.method) THEN
        RAISE EXCEPTION 'Payment method is unavailable for this event' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER require_offered_method BEFORE INSERT ON payment FOR EACH ROW EXECUTE FUNCTION offered_payment_method();
ALTER TABLE wedding ADD receipt_prefix varchar(12) CHECK(receipt_prefix ~ '^[A-Z0-9]{1,12}$'),
    ADD count_review varchar(12) NOT NULL DEFAULT 'VARIANCE' CHECK(count_review IN ('VARIANCE','ALL_COUNTS'));
ALTER TABLE gift_receipt ADD receipt_code varchar(80);
CREATE FUNCTION versioned_receipt_code() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.version=1 THEN
        SELECT concat_ws('-',receipt_prefix,NEW.event_id,NEW.gift_id) INTO NEW.receipt_code FROM wedding WHERE id=NEW.event_id;
    ELSE
        SELECT coalesce(receipt_code,NEW.event_id||'-'||NEW.gift_id) INTO NEW.receipt_code FROM gift_receipt WHERE gift_id=NEW.gift_id AND version=1;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER versioned_receipt_code BEFORE INSERT ON gift_receipt FOR EACH ROW EXECUTE FUNCTION versioned_receipt_code();
CREATE TABLE event_policy_revision (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,actor bigint NOT NULL REFERENCES app_user,
    effective_at timestamptz NOT NULL DEFAULT now(),before_value jsonb NOT NULL,after_value jsonb NOT NULL
);
CREATE TRIGGER preserve_event_policy BEFORE UPDATE OR DELETE ON event_policy_revision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
ALTER TABLE user_notice ADD archived_at timestamptz,ADD redacted_at timestamptz;
-- For earlier archives, start the retention clock at migration. Their original archive time is unknown.
UPDATE user_notice SET archived_at=now() WHERE archived;
CREATE INDEX archived_notice_retention ON user_notice(archived_at) WHERE archived AND redacted_at IS NULL;
CREATE FUNCTION notice_display_value(recipient_id bigint,ceremony_id bigint,requested_key text) RETURNS text LANGUAGE sql STABLE AS $$
    WITH ceremony AS (
        SELECT w.id,w.workspace_id FROM wedding w WHERE w.id=ceremony_id AND (w.owner_id=recipient_id OR EXISTS(
            SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=recipient_id)))
    SELECT coalesce((SELECT value FROM current_display_setting d WHERE setting=requested_key AND value IS NOT NULL AND
        ((scope='USER' AND target=recipient_id) OR (scope='EVENT' AND target=(SELECT id FROM ceremony))
        OR (scope='WORKSPACE' AND target=(SELECT workspace_id FROM ceremony)) OR scope='PLATFORM')
        ORDER BY CASE scope WHEN 'USER' THEN 1 WHEN 'EVENT' THEN 2 WHEN 'WORKSPACE' THEN 3 ELSE 4 END LIMIT 1),
        CASE requested_key WHEN 'timezone' THEN 'Asia/Phnom_Penh' ELSE 'en' END)
$$;
