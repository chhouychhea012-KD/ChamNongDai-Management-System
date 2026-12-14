ALTER TABLE plan_task ADD readiness_check varchar(20)
    CHECK (readiness_check IN ('details','station','owner','reviewer','staffing','backup','verification'));
CREATE UNIQUE INDEX open_readiness_task ON plan_task(event_id,readiness_check)
    WHERE readiness_check IS NOT NULL AND NOT archived AND status <> 'DONE';

ALTER TABLE readiness_attestation
    ADD review_kind varchar(15) NOT NULL DEFAULT 'REVIEW' CHECK (review_kind IN ('REVIEW','READY','ACTIVE')),
    ADD checklist_version smallint CHECK (checklist_version > 0),
    ADD passed_checks text;
