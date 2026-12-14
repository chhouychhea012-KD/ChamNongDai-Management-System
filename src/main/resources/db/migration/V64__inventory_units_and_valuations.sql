ALTER TABLE event_item_category ADD COLUMN khmer_name varchar(80),
    ADD COLUMN unit varchar(8) NOT NULL DEFAULT 'PIECE' CHECK(unit IN ('PIECE','PAIR','SET','BOX')),
    ADD COLUMN fallback boolean NOT NULL DEFAULT false, ADD UNIQUE(event_id,id);
CREATE UNIQUE INDEX one_fallback_item_category ON event_item_category(event_id) WHERE fallback;
CREATE FUNCTION seed_inventory_categories(target bigint) RETURNS void LANGUAGE sql AS $$
    INSERT INTO event_item_category(event_id,name,khmer_name,fallback) VALUES
    (target,'Other','ផ្សេងទៀត',true),(target,'Gold','មាស',false),(target,'Jewelry','គ្រឿងអលង្ការ',false),
    (target,'Household','សម្ភារៈគ្រួសារ',false)
    ON CONFLICT(event_id,name) DO UPDATE SET fallback=excluded.fallback,
        khmer_name=coalesce(event_item_category.khmer_name,excluded.khmer_name)
$$;
SELECT seed_inventory_categories(id) FROM wedding;
UPDATE event_item_category SET active=true WHERE fallback;
CREATE FUNCTION seed_new_inventory() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN PERFORM seed_inventory_categories(NEW.id); RETURN NEW; END $$;
CREATE TRIGGER new_event_inventory AFTER INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION seed_new_inventory();
ALTER TABLE gift_item ADD COLUMN item_category_id bigint, ADD COLUMN unit varchar(8) NOT NULL DEFAULT 'PIECE'
    CHECK(unit IN ('COUNT','PIECE','PAIR','SET','BOX')), ADD COLUMN valuation_date date, ADD COLUMN valuation_source varchar(240),
    ADD FOREIGN KEY(event_id,item_category_id) REFERENCES event_item_category(event_id,id),
    ADD CHECK((valuation_date IS NULL AND valuation_source IS NULL) OR
              (estimated_amount IS NOT NULL AND valuation_date IS NOT NULL AND valuation_source IS NOT NULL));
-- Earlier records stored a count but did not identify a measurement unit.
UPDATE gift_item SET unit='COUNT';
UPDATE gift_item i SET item_category_id=c.id FROM event_item_category c WHERE c.event_id=i.event_id AND c.name=i.category;
CREATE FUNCTION initial_item_category() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.item_category_id IS NULL THEN
        SELECT id,unit,name INTO NEW.item_category_id,NEW.unit,NEW.category FROM event_item_category
        WHERE event_id=NEW.event_id AND (name=NEW.category OR fallback) ORDER BY (name=NEW.category) DESC LIMIT 1;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER initialize_item_unit BEFORE INSERT ON gift_item FOR EACH ROW EXECUTE FUNCTION initial_item_category();
CREATE INDEX inventory_category_status ON gift_item(event_id,item_category_id,custody_status);
