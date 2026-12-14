CREATE TABLE payment_replacement (
    source_id bigint PRIMARY KEY,new_id bigint NOT NULL UNIQUE,event_id bigint NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user,reason varchar(500) NOT NULL,request_key uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),UNIQUE(event_id,request_key),
    FOREIGN KEY(event_id,source_id) REFERENCES payment(event_id,id),
    FOREIGN KEY(event_id,new_id) REFERENCES payment(event_id,id),CHECK(source_id<>new_id)
);
CREATE TRIGGER payment_replacement_immutable BEFORE UPDATE OR DELETE ON payment_replacement
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE legacy_payment_match(
    payment_id bigint PRIMARY KEY, event_id bigint NOT NULL,account_id bigint NOT NULL,statement_id bigint NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user,reason varchar(500) NOT NULL,matched_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,payment_id) REFERENCES payment(event_id,id),
    FOREIGN KEY(event_id,account_id) REFERENCES receiving_account(event_id,id),
    FOREIGN KEY(event_id,statement_id) REFERENCES bank_statement_line(event_id,id)
);
CREATE TRIGGER legacy_payment_match_immutable BEFORE UPDATE OR DELETE ON legacy_payment_match
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
