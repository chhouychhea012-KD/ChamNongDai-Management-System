CREATE TABLE readiness_attestation (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,actor_id bigint NOT NULL REFERENCES app_user,
    backup_ready boolean NOT NULL,verification_ready boolean NOT NULL,
    evidence varchar(500) NOT NULL,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX latest_readiness ON readiness_attestation(event_id,id DESC);
CREATE TRIGGER readiness_history_immutable BEFORE UPDATE OR DELETE ON readiness_attestation FOR EACH ROW EXECUTE FUNCTION deny_mutation();
