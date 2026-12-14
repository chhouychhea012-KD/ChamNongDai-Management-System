CREATE VIEW cashier_shift_balance AS
SELECT s.*,
       s.opening_usd + COALESCE(m.usd, 0) AS expected_usd,
       s.opening_khr + COALESCE(m.khr, 0) AS expected_khr
FROM cashier_shift s
LEFT JOIN LATERAL (
    SELECT SUM(amount) FILTER (WHERE currency = 'USD') AS usd,
           SUM(amount) FILTER (WHERE currency = 'KHR') AS khr
    FROM cash_movement
    WHERE shift_id = s.id
) m ON true;

CREATE INDEX cash_movement_shift ON cash_movement(shift_id);
