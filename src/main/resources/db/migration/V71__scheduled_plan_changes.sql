ALTER TABLE billing_invoice DROP CONSTRAINT billing_invoice_status_check,
    ADD CONSTRAINT billing_invoice_status_check CHECK(status IN ('SCHEDULED','OPEN','VOID','PAID')),
    ADD effective_at timestamptz, ADD preceding_invoice bigint REFERENCES billing_invoice,
    ADD CHECK ((effective_at IS NULL)=(preceding_invoice IS NULL)),
    ADD CHECK (status<>'SCHEDULED' OR effective_at IS NOT NULL);
DROP INDEX one_open_invoice;
CREATE UNIQUE INDEX one_open_invoice ON billing_invoice(workspace_id) WHERE status IN ('OPEN','SCHEDULED');
CREATE INDEX due_plan_changes ON billing_invoice(effective_at,id) WHERE status='SCHEDULED';
