CREATE TABLE planning_review_policy (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding,
    mode text NOT NULL CHECK (mode IN ('SINGLE','SEQUENTIAL','PARALLEL')),
    reviewer_ids bigint[] NOT NULL,
    created_by bigint NOT NULL REFERENCES app_user,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (event_id,id),
    CHECK (array_position(reviewer_ids,NULL) IS NULL),
    CHECK ((mode='SINGLE' AND cardinality(reviewer_ids)=0)
        OR (mode<>'SINGLE' AND cardinality(reviewer_ids)>0))
);
ALTER TABLE budget_allocation ADD UNIQUE(event_id,id);
CREATE TABLE planning_review_request (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding,
    budget_id bigint UNIQUE,
    expense_id bigint UNIQUE,
    policy_id bigint,
    mode text NOT NULL CHECK (mode IN ('SINGLE','SEQUENTIAL','PARALLEL')),
    reviewer_ids bigint[] NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,budget_id) REFERENCES budget_allocation(event_id,id),
    FOREIGN KEY(event_id,expense_id) REFERENCES plan_expense(event_id,id),
    FOREIGN KEY(event_id,policy_id) REFERENCES planning_review_policy(event_id,id),
    CHECK (num_nonnulls(budget_id,expense_id)=1),
    CHECK (cardinality(reviewer_ids)>0 AND array_position(reviewer_ids,NULL) IS NULL)
);
CREATE TABLE planning_review_decision (
    request_id bigint NOT NULL REFERENCES planning_review_request,
    reviewer bigint NOT NULL REFERENCES app_user,
    approved boolean NOT NULL,
    note varchar(400),
    decided_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(request_id,reviewer)
);
CREATE TABLE planning_review_withdrawal (
    request_id bigint PRIMARY KEY REFERENCES planning_review_request,
    actor bigint NOT NULL REFERENCES app_user,
    reason varchar(400) NOT NULL,
    withdrawn_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX planning_review_history ON planning_review_request(event_id,id DESC);
CREATE TRIGGER immutable_planning_rule BEFORE UPDATE OR DELETE ON planning_review_policy FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER immutable_planning_request BEFORE UPDATE OR DELETE ON planning_review_request FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER immutable_planning_decision BEFORE UPDATE OR DELETE ON planning_review_decision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER immutable_planning_withdrawal BEFORE UPDATE OR DELETE ON planning_review_withdrawal FOR EACH ROW EXECUTE FUNCTION deny_mutation();
