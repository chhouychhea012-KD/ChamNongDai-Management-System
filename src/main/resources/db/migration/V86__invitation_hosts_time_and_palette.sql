ALTER TABLE invitation_draft ADD hosts varchar(240), ADD start_time time,
    ADD accent varchar(12) NOT NULL DEFAULT 'THEME' CHECK(accent IN ('THEME','PLUM','FOREST','INDIGO'));
ALTER TABLE invitation_page ADD hosts varchar(240), ADD start_time time,
    ADD accent varchar(12) NOT NULL DEFAULT 'THEME' CHECK(accent IN ('THEME','PLUM','FOREST','INDIGO'));
ALTER TABLE invitation_revision ADD hosts varchar(240), ADD start_time time,
    ADD accent varchar(12) NOT NULL DEFAULT 'THEME' CHECK(accent IN ('THEME','PLUM','FOREST','INDIGO'));
CREATE OR REPLACE FUNCTION record_invitation_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO invitation_revision(event_id,version,heading,message,venue,scheduled,deadline,theme,hosts,start_time,accent)
    VALUES(NEW.event_id,NEW.version,NEW.heading,NEW.message,NEW.venue,NEW.scheduled,NEW.deadline,NEW.theme,NEW.hosts,NEW.start_time,NEW.accent);
    RETURN NEW;
END $$;

ALTER TABLE guest_import ADD row_count integer, ADD error_count integer;
UPDATE guest_import j SET row_count=r.rows,error_count=r.errors FROM
    (SELECT job_id,count(*) AS rows,count(issue) AS errors FROM guest_import_row GROUP BY job_id) r WHERE j.id=r.job_id;
UPDATE guest_import SET row_count=created_count,error_count=0 WHERE row_count IS NULL AND created_count IS NOT NULL;

ALTER TABLE gift_receipt ADD hosts_at_receipt varchar(260);
CREATE FUNCTION capture_receipt_hosts() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.version=1 THEN
        SELECT coalesce(nullif(host_name,''),nullif(concat_ws(' & ',nullif(bride,''),nullif(groom,'')),'')) INTO NEW.hosts_at_receipt
        FROM wedding WHERE id=NEW.event_id;
        SELECT coalesce(string_agg(CASE WHEN i.quantity=1 AND i.unit='PIECE' AND c.fallback THEN i.description
            ELSE concat(i.description,' (',i.quantity,' ',i.unit,' · ',i.category,')') END,', ' ORDER BY i.id),'')
        INTO NEW.items FROM gift_item i LEFT JOIN event_item_category c ON c.id=i.item_category_id
        WHERE i.gift_id=NEW.gift_id AND i.event_id=NEW.event_id;
    ELSE
        SELECT hosts_at_receipt INTO NEW.hosts_at_receipt FROM gift_receipt WHERE gift_id=NEW.gift_id AND version=1;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER record_receipt_hosts BEFORE INSERT ON gift_receipt FOR EACH ROW EXECUTE FUNCTION capture_receipt_hosts();
