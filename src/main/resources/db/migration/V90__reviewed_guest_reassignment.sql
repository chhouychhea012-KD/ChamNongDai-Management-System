ALTER TABLE gift_identity_request ADD COLUMN target_guest bigint,
    ADD FOREIGN KEY(event_id,target_guest) REFERENCES guest(event_id,id);
CREATE OR REPLACE VIEW effective_gift AS
SELECT g.id,g.event_id,coalesce(link.target_guest,g.guest_id) AS guest_id,g.created_by,g.created_at,g.note,g.request_key,
       g.giver_name AS original_giver,g.side AS original_side,g.guest_group_at_receipt AS original_group,
       coalesce(a.giver,g.giver_name) AS giver_name,coalesce(a.side,g.side) AS side,
       CASE WHEN a.id IS NULL THEN g.guest_group_at_receipt ELSE a.group_name END AS group_label,
       coalesce(a.id,0) AS identity_revision,g.station_at_receipt,g.station_name_at_receipt
FROM gift g
LEFT JOIN LATERAL (SELECT r.id,r.giver,r.side,r.group_name FROM gift_identity_request r
    WHERE r.gift_id=g.id AND r.status='APPROVED' ORDER BY r.id DESC LIMIT 1) a ON true
LEFT JOIN LATERAL (SELECT r.target_guest FROM gift_identity_request r
    WHERE r.gift_id=g.id AND r.status='APPROVED' AND r.target_guest IS NOT NULL ORDER BY r.id DESC LIMIT 1) link ON true;
