ALTER TABLE audit_log ADD COLUMN correlation_id uuid;
CREATE INDEX audit_correlation ON audit_log(correlation_id) WHERE correlation_id IS NOT NULL;
