CREATE TABLE gift_receipt (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,gift_id bigint NOT NULL,
    version integer NOT NULL CHECK(version>0),issued_at timestamptz NOT NULL DEFAULT now(),
    giver varchar(160) NOT NULL,side varchar(10) NOT NULL,event_name varchar(160) NOT NULL,
    recorded_at timestamptz NOT NULL,cashier varchar(120) NOT NULL,items text NOT NULL,
    usd numeric NOT NULL,khr numeric NOT NULL,pending_usd numeric NOT NULL,pending_khr numeric NOT NULL,
    FOREIGN KEY(event_id,gift_id) REFERENCES gift(event_id,id), UNIQUE(gift_id,version)
);
CREATE TRIGGER receipt_immutable BEFORE UPDATE OR DELETE ON gift_receipt FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE VIEW printable_gift AS
SELECT g.event_id,g.id AS gift_id,g.giver_name AS giver,g.side,w.name AS event_name,
       g.created_at AS recorded_at,u.display_name AS cashier,
       coalesce((SELECT string_agg(i.description,', ' ORDER BY i.id) FROM gift_item i WHERE i.gift_id=g.id),'') AS items,
       coalesce(l.usd,0) AS usd,coalesce(l.khr,0) AS khr,coalesce(p.pending_usd,0) AS pending_usd,
       coalesce(p.pending_khr,0) AS pending_khr
FROM gift g JOIN wedding w ON w.id=g.event_id JOIN app_user u ON u.id=g.created_by
LEFT JOIN LATERAL (
    SELECT sum(l.amount) FILTER (WHERE l.currency='USD') AS usd,
           sum(l.amount) FILTER (WHERE l.currency='KHR') AS khr
    FROM payment p JOIN ledger_entry l ON l.payment_id=p.id WHERE p.gift_id=g.id
) l ON true
LEFT JOIN LATERAL (
    SELECT sum(amount) FILTER(WHERE currency='USD') AS pending_usd,sum(amount) FILTER(WHERE currency='KHR') AS pending_khr
    FROM payment WHERE gift_id=g.id AND status='PENDING'
) p ON true;
INSERT INTO gift_receipt(event_id,gift_id,giver,side,event_name,recorded_at,cashier,items,usd,khr,pending_usd,pending_khr,version)
SELECT v.*,1 FROM printable_gift v;
CREATE INDEX IF NOT EXISTS payment_gift_index ON payment(gift_id);
CREATE INDEX IF NOT EXISTS item_gift_index ON gift_item(gift_id);
CREATE INDEX IF NOT EXISTS ledger_payment_index ON ledger_entry(payment_id);
