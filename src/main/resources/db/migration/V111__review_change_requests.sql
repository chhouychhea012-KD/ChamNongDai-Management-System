CREATE TABLE review_change_request (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding(id),
    kind varchar(16) NOT NULL CHECK(kind IN ('PAYMENT','CORRECTION','VOID','REFUND','AMENDMENT','HANDOVER','RECOVERY','BUDGET','EXPENSE','IDENTITY','ACTIVATION')),
    original_id bigint NOT NULL,
    maker bigint NOT NULL REFERENCES app_user(id),
    reviewer bigint NOT NULL REFERENCES app_user(id) CHECK(reviewer<>maker),
    reason varchar(400) NOT NULL CHECK(length(trim(reason))>0),
    proposal jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(event_id,kind,original_id),
    UNIQUE(id,event_id,kind)
);
CREATE TABLE review_change_submission (
    change_id bigint PRIMARY KEY,
    event_id bigint NOT NULL,
    kind varchar(16) NOT NULL,
    revised_id bigint NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user(id),
    explanation varchar(400) NOT NULL CHECK(length(trim(explanation))>0),
    proposal jsonb NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(change_id,event_id,kind) REFERENCES review_change_request(id,event_id,kind),
    UNIQUE(event_id,kind,revised_id)
);
CREATE TRIGGER review_change_immutable BEFORE UPDATE OR DELETE ON review_change_request FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER review_submission_immutable BEFORE UPDATE OR DELETE ON review_change_submission FOR EACH ROW EXECUTE FUNCTION deny_mutation();

-- Historical rejected contractual proposals retain their identity. Each agreement has at most one live liability.
ALTER TABLE plan_expense DROP CONSTRAINT plan_expense_source_quote_key;
CREATE UNIQUE INDEX contract_active_invoice ON plan_expense(source_quote) WHERE source_quote IS NOT NULL AND status NOT IN ('REJECTED','CANCELLED');
