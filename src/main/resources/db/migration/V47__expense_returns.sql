ALTER TABLE plan_expense DROP CONSTRAINT plan_expense_status_check;
ALTER TABLE plan_expense ADD CHECK(status IN ('DRAFT','PENDING','APPROVED','REJECTED','CANCELLED'));
CREATE TABLE expense_return (
    id bigserial PRIMARY KEY,expense_id bigint NOT NULL,event_id bigint NOT NULL,amount numeric(18,2) NOT NULL CHECK(amount>0),
    reference varchar(120) NOT NULL,reason varchar(400) NOT NULL,recorded_by bigint NOT NULL REFERENCES app_user,
    received_at timestamptz NOT NULL DEFAULT now(),FOREIGN KEY(event_id,expense_id) REFERENCES plan_expense(event_id,id),
    UNIQUE(expense_id,reference)
);
CREATE TRIGGER expense_return_immutable BEFORE UPDATE OR DELETE ON expense_return FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE VIEW expense_net_payment AS
SELECT event_id,expense_id,amount,reference,paid_by AS actor,paid_at AS posted_at,'PAYMENT'::text AS kind FROM expense_payment
UNION ALL SELECT event_id,expense_id,-amount,reference,recorded_by,received_at,'RETURN' FROM expense_return;
