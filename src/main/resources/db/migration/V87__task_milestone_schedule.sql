ALTER TABLE task_milestone ADD COLUMN start_date date,
    ADD COLUMN prerequisite_id bigint,
    ADD COLUMN completed_at timestamptz,
    ADD COLUMN completed_by bigint REFERENCES app_user(id),
    ADD FOREIGN KEY(event_id,prerequisite_id) REFERENCES task_milestone(event_id,id),
    ADD CHECK(start_date IS NULL OR start_date<=due_date),
    ADD CHECK(prerequisite_id IS NULL OR prerequisite_id<>id),
    ADD CHECK((completed_at IS NULL)=(completed_by IS NULL));

CREATE TABLE task_assignment_history(
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,task_id bigint NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user,assignee_id bigint NOT NULL REFERENCES app_user,
    changed_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,task_id) REFERENCES plan_task(event_id,id)
);
CREATE TRIGGER task_assignment_history_immutable BEFORE UPDATE OR DELETE ON task_assignment_history
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
