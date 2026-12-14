CREATE TABLE event_audit_access (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding,
    actor_id bigint NOT NULL REFERENCES app_user,
    operation text NOT NULL CHECK(operation IN ('VIEW','EXPORT')),
    created_at timestamptz NOT NULL DEFAULT now(),
    row_count integer NOT NULL CHECK(row_count>=0),
    correlation_id uuid
);
CREATE INDEX event_audit_reads ON event_audit_access(event_id,created_at);
CREATE TRIGGER immutable_audit_access BEFORE UPDATE OR DELETE ON event_audit_access
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
