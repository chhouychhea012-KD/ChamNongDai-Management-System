ALTER TABLE gift ADD COLUMN shift_at_receipt bigint;
ALTER TABLE gift ADD FOREIGN KEY (event_id, shift_at_receipt) REFERENCES cashier_shift(event_id, id);

-- Money movements have an explicit shift. Other historical gifts can be attributed
-- only if their saved station, recorder and timestamp identify exactly one shift.
WITH cash_shifts AS (
    SELECT event_id, gift_id, min(shift_id) AS shift_id FROM payment
    WHERE method='CASH' GROUP BY event_id, gift_id HAVING count(DISTINCT shift_id)=1
)
UPDATE gift g SET shift_at_receipt=p.shift_id FROM cash_shifts p
WHERE (g.event_id,g.id)=(p.event_id,p.gift_id);

WITH recorded_shifts AS (
    SELECT g.id, min(s.id) AS shift_id FROM gift g JOIN cashier_shift s
      ON s.event_id=g.event_id AND s.user_id=g.created_by AND s.station_id=g.station_at_receipt
      AND s.opened_at <= g.created_at AND (s.closed_at IS NULL OR g.created_at < s.closed_at)
    WHERE g.shift_at_receipt IS NULL GROUP BY g.id HAVING count(*)=1
)
UPDATE gift g SET shift_at_receipt=s.shift_id FROM recorded_shifts s WHERE g.id=s.id;

CREATE INDEX gift_shift_history ON gift(event_id, shift_at_receipt, id DESC) WHERE shift_at_receipt IS NOT NULL;
CREATE OR REPLACE FUNCTION snapshot_gift_station() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT s.id,s.station_id,st.name,st.code
      INTO NEW.shift_at_receipt,NEW.station_at_receipt,NEW.station_name_at_receipt,NEW.station_code_at_receipt
    FROM cashier_shift s JOIN station st ON st.id=s.station_id
    WHERE s.event_id=NEW.event_id AND s.user_id=NEW.created_by AND s.status='OPEN';
    RETURN NEW;
END $$;
