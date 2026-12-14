ALTER TABLE budget_allocation ADD effective_from date,ADD effective_until date,
    ADD CHECK(effective_from IS NULL OR effective_until IS NULL OR effective_until>=effective_from);
ALTER TABLE expense_payment ADD funding_account bigint,
    ADD FOREIGN KEY(event_id,funding_account) REFERENCES custody_account(event_id,id);
ALTER TABLE expense_return ADD funding_account bigint,
    ADD FOREIGN KEY(event_id,funding_account) REFERENCES custody_account(event_id,id);
CREATE OR REPLACE VIEW custody_balance AS
SELECT a.*,coalesce(sum(m.amount) FILTER(WHERE m.currency='USD'),0) AS usd,
       coalesce(sum(m.amount) FILTER(WHERE m.currency='KHR'),0) AS khr
FROM custody_account a LEFT JOIN (
    SELECT account_id,currency,amount FROM custody_movement
    UNION ALL SELECT p.funding_account,e.currency,-p.amount FROM expense_payment p
      JOIN plan_expense e ON e.id=p.expense_id WHERE p.funding_account IS NOT NULL
    UNION ALL SELECT r.funding_account,e.currency,r.amount FROM expense_return r
      JOIN plan_expense e ON e.id=r.expense_id WHERE r.funding_account IS NOT NULL
) m ON m.account_id=a.id GROUP BY a.id;
