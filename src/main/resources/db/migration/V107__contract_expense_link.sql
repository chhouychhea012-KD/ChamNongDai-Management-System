ALTER TABLE plan_expense ADD COLUMN source_quote bigint UNIQUE REFERENCES vendor_quote(id);
CREATE INDEX contract_due ON contract_deliverable(quote_id,due_date) WHERE accepted_at IS NULL;
