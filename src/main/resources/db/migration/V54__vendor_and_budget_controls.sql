ALTER TABLE wedding ADD block_over_budget boolean NOT NULL DEFAULT false;
ALTER TABLE plan_vendor ADD notes varchar(400), ADD source_vendor bigint REFERENCES plan_vendor;
CREATE UNIQUE INDEX vendor_reuse_once ON plan_vendor(event_id,source_vendor) WHERE source_vendor IS NOT NULL;
CREATE TABLE planning_category (
    event_id bigint NOT NULL REFERENCES wedding, name varchar(80) NOT NULL,
    PRIMARY KEY(event_id,name)
);
ALTER TABLE plan_expense ADD expense_date date, ADD recorded_fx numeric(18,4) CHECK(recorded_fx>0);
UPDATE plan_expense SET expense_date=(created_at AT TIME ZONE 'Asia/Phnom_Penh')::date;
ALTER TABLE plan_expense ALTER COLUMN expense_date SET NOT NULL;
ALTER TABLE vendor_quote ADD signed_date date, ADD deposit numeric(18,2) CHECK(deposit>=0 AND deposit<=amount);
CREATE TABLE contract_deliverable (
    id bigserial PRIMARY KEY, quote_id bigint NOT NULL REFERENCES vendor_quote, description varchar(240) NOT NULL,
    due_date date NOT NULL, accepted_by bigint REFERENCES app_user, accepted_at timestamptz, evidence varchar(400)
);
