CREATE TABLE receiving_account (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,bank_name varchar(80) NOT NULL,
    account_suffix varchar(4) NOT NULL,currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),
    scope_key char(64) NOT NULL,active boolean NOT NULL DEFAULT true,created_by bigint NOT NULL REFERENCES app_user,
    created_at timestamptz NOT NULL DEFAULT now(),verified_by bigint REFERENCES app_user,verified_at timestamptz,
    CHECK(verified_by<>created_by),UNIQUE(event_id,id),UNIQUE(event_id,scope_key,currency),UNIQUE(event_id,id,scope_key)
);
CREATE TABLE bank_statement_line (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,account_id bigint NOT NULL,
    reference varchar(160) NOT NULL,amount numeric(18,2) NOT NULL CHECK(amount>0),
    currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR') AND (currency='USD' OR amount=trunc(amount))),
    transaction_date date NOT NULL,entered_by bigint NOT NULL REFERENCES app_user,created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,account_id) REFERENCES receiving_account(event_id,id),UNIQUE(event_id,id)
);
CREATE UNIQUE INDEX bank_statement_reference ON bank_statement_line(account_id,lower(reference));
CREATE TRIGGER bank_statement_immutable BEFORE UPDATE OR DELETE ON bank_statement_line FOR EACH ROW EXECUTE FUNCTION deny_mutation();
ALTER TABLE payment ADD COLUMN receiving_account_id bigint,ADD COLUMN bank_scope char(64),
    ADD COLUMN statement_line_id bigint UNIQUE,ADD FOREIGN KEY(event_id,receiving_account_id,bank_scope)
      REFERENCES receiving_account(event_id,id,scope_key),
    ADD FOREIGN KEY(event_id,statement_line_id) REFERENCES bank_statement_line(event_id,id),
    ADD CHECK(num_nonnulls(receiving_account_id,bank_scope) IN (0,2));
DROP INDEX unique_bank_reference;
CREATE UNIQUE INDEX unique_legacy_bank_reference ON payment(event_id,lower(reference))
    WHERE method<>'CASH' AND status<>'REJECTED' AND bank_scope IS NULL;
CREATE UNIQUE INDEX unique_receiving_bank_reference ON payment(bank_scope,lower(reference))
    WHERE method<>'CASH' AND status<>'REJECTED' AND bank_scope IS NOT NULL;
