ALTER TABLE plan_task ADD start_date date, ADD archived boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT task_dates CHECK(start_date IS NULL OR start_date<=due_date);
ALTER TABLE task_milestone ADD archived boolean NOT NULL DEFAULT false;
CREATE TABLE task_check (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, task_id bigint NOT NULL REFERENCES plan_task,
    label varchar(160) NOT NULL, complete boolean NOT NULL DEFAULT false, updated_by bigint NOT NULL REFERENCES app_user
);
CREATE INDEX task_check_parent ON task_check(event_id,task_id,id);
