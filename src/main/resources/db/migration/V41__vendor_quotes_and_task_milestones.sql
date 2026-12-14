CREATE TABLE vendor_quote (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,vendor_id bigint NOT NULL,scope varchar(400) NOT NULL,
    currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),amount numeric(18,2) NOT NULL
        CHECK(amount>0 AND (currency='USD' OR amount=trunc(amount))),valid_until date NOT NULL,
    terms varchar(500),selected_by bigint REFERENCES app_user,selection_reason varchar(400),contract_ref varchar(160),
    accepted_by bigint REFERENCES app_user,delivery_note varchar(400), FOREIGN KEY(event_id,vendor_id) REFERENCES plan_vendor(event_id,id)
);
CREATE TABLE task_milestone (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,name varchar(160) NOT NULL,
    due_date date NOT NULL,owner_id bigint NOT NULL REFERENCES app_user,UNIQUE(event_id,id)
);
ALTER TABLE plan_task ADD COLUMN milestone_id bigint, ADD FOREIGN KEY(event_id,milestone_id) REFERENCES task_milestone(event_id,id);
CREATE TABLE task_comment (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,task_id bigint NOT NULL,actor_id bigint NOT NULL REFERENCES app_user,
    body varchar(500) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),FOREIGN KEY(event_id,task_id) REFERENCES plan_task(event_id,id)
);
CREATE INDEX task_discussion ON task_comment(event_id,task_id,id);
