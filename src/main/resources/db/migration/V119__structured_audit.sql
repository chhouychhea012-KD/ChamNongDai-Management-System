-- Old journal entries are retained exactly as written. New structured fields may be unknown.
ALTER TABLE audit_log ADD COLUMN target_type varchar(48), ADD COLUMN target_id varchar(100),
    ADD COLUMN outcome varchar(16) CHECK(outcome IN ('SUCCESS','REJECTED','DENIED','FAILED','CANCELLED')),
    ADD COLUMN before_state jsonb CHECK(before_state IS NULL OR jsonb_typeof(before_state)='object'),
    ADD COLUMN after_state jsonb CHECK(after_state IS NULL OR jsonb_typeof(after_state)='object'),
    ADD COLUMN change_reason varchar(500);
ALTER TABLE audit_log ALTER COLUMN outcome SET DEFAULT 'SUCCESS';
CREATE INDEX audit_scoped_target ON audit_log(event_id,target_id,id DESC) WHERE target_id IS NOT NULL;
ALTER TABLE workspace_audit ADD COLUMN correlation_id uuid, ADD COLUMN outcome varchar(16),
    ADD COLUMN before_state jsonb, ADD COLUMN after_state jsonb;
ALTER TABLE workspace_audit ALTER COLUMN outcome SET DEFAULT 'SUCCESS';

-- Explicitly classify authentication decisions when the request cannot identify an account.
CREATE FUNCTION classify_auth_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.action='LOGIN_FAILED' THEN NEW.outcome:='DENIED'; END IF;
    IF NEW.action IN ('LOGIN_FAILED','LOGIN_PASSWORD_ACCEPTED','PASSWORD_CHANGED','EMAIL_VERIFIED','PASSWORD_RESET',
        'MFA_ENABLED','MFA_CHALLENGE_PASSED','PROFILE_UPDATED','ACCOUNT_CLOSED') THEN
        NEW.target_type:='ACCOUNT'; NEW.target_id:=NEW.actor_id::text;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER classify_authentication BEFORE INSERT ON audit_log FOR EACH ROW EXECUTE FUNCTION classify_auth_audit();
CREATE INDEX audit_recent_patterns ON audit_log(created_at,action,actor_id);

-- Aggregate signals for operator investigation. Queries do not modify or repair source evidence.
CREATE VIEW audit_anomaly AS
SELECT NULL::bigint event_id,'REPEATED_LOGIN_FAILURE' signal,actor_id,actor_id::text target_id,count(*) occurrences,
       min(created_at) first_seen,max(created_at) last_seen
FROM audit_log WHERE action='LOGIN_FAILED' AND actor_id IS NOT NULL AND created_at>=now()-interval '15 minutes'
GROUP BY actor_id HAVING count(*)>=5
UNION ALL
SELECT NULL::bigint,'REPEATED_ACCOUNT_CHANGES',NULL::bigint,target_id,count(*),min(created_at),max(created_at)
FROM audit_log WHERE event_id IS NULL AND action IN ('ACCOUNT_STATUS','PLATFORM_ROLE_CHANGED') AND target_id IS NOT NULL
    AND created_at>=now()-interval '1 hour'
GROUP BY target_id HAVING count(*)>=3
UNION ALL
SELECT event_id,'FREQUENT_EXPORTS',actor_id,NULL::text,count(*),min(created_at),max(created_at)
FROM audit_log WHERE right(action,9)='_EXPORTED' AND actor_id IS NOT NULL AND created_at>=now()-interval '1 hour'
GROUP BY event_id,actor_id HAVING count(*)>=20;
