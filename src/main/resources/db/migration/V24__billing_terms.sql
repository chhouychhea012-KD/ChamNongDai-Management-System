ALTER TABLE plan_version ADD COLUMN trial_days integer NOT NULL DEFAULT 0 CHECK(trial_days BETWEEN 0 AND 365),
 ADD COLUMN invoice_due_days integer NOT NULL DEFAULT 0 CHECK(invoice_due_days BETWEEN 0 AND 365);
ALTER TABLE billing_invoice ADD COLUMN due_at timestamptz, ADD COLUMN trial boolean NOT NULL DEFAULT false;
CREATE UNIQUE INDEX workspace_plan_trial ON billing_invoice(workspace_id,plan_id) WHERE trial;

