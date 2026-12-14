CREATE TABLE event_decision_policy(
 id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding(id),kind varchar(16) NOT NULL,
 mode varchar(12) NOT NULL CHECK(mode IN ('DOMAIN','SEQUENTIAL','PARALLEL')),reviewers bigint[] NOT NULL,
 actor_id bigint NOT NULL REFERENCES app_user(id),created_at timestamptz NOT NULL DEFAULT now(),
 CHECK((mode='DOMAIN' AND cardinality(reviewers)=0) OR (mode<>'DOMAIN' AND cardinality(reviewers) BETWEEN 1 AND 12))
);
CREATE INDEX event_decision_current ON event_decision_policy(event_id,kind,id DESC);
ALTER TABLE planning_review_decision ADD COLUMN evidence_files jsonb;
CREATE TABLE event_decision_target(
 id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding(id),kind varchar(16) NOT NULL,
 source_id bigint NOT NULL,source_version bigint NOT NULL,maker bigint NOT NULL REFERENCES app_user(id),
 policy_id bigint REFERENCES event_decision_policy(id),mode varchar(12) NOT NULL,reviewers bigint[] NOT NULL,
 prior jsonb,proposal jsonb NOT NULL,evidence_files jsonb NOT NULL DEFAULT '[]'::jsonb,
 submitted_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(event_id,kind,source_id,source_version)
);
CREATE INDEX event_decision_current_target ON event_decision_target(event_id,kind,source_id,source_version DESC);
CREATE TABLE event_decision_vote(
 target_id bigint NOT NULL REFERENCES event_decision_target,actor_id bigint NOT NULL REFERENCES app_user(id),
 approved boolean NOT NULL,note varchar(500),evidence_key varchar(200),decided_at timestamptz NOT NULL DEFAULT now(),PRIMARY KEY(target_id,actor_id)
);
CREATE TRIGGER keep_event_decision_policy BEFORE UPDATE OR DELETE ON event_decision_policy FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER keep_event_decision_target BEFORE UPDATE OR DELETE ON event_decision_target FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER keep_event_decision_vote BEFORE UPDATE OR DELETE ON event_decision_vote FOR EACH ROW EXECUTE FUNCTION deny_mutation();
ALTER TABLE event_decision_vote ADD COLUMN evidence_files jsonb NOT NULL DEFAULT '[]'::jsonb;
CREATE TABLE event_decision_return (
 target_id bigint PRIMARY KEY REFERENCES event_decision_target(id), actor_id bigint NOT NULL REFERENCES app_user(id),
 note varchar(500),returned_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER keep_event_decision_return BEFORE UPDATE OR DELETE ON event_decision_return FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE VIEW current_event_decision AS
SELECT d.*,EXISTS(
    SELECT 1 FROM unnest(d.reviewers) assigned(uid) WHERE NOT EXISTS(
        SELECT 1 FROM wedding w JOIN app_user u ON u.id=assigned.uid AND u.enabled AND u.lifecycle='ACTIVE'
        LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=u.id WHERE w.id=d.event_id AND
        ((w.owner_id=u.id AND d.kind NOT IN ('FINALIZATION','AMENDMENT')) OR m.role='MANAGER' OR (m.role='FINANCE' AND d.kind<>'ACTIVATION'))))
    AS blocked
FROM (SELECT DISTINCT ON(event_id,kind,source_id) id,event_id,kind,source_id,maker,mode,reviewers,source_version
      FROM event_decision_target ORDER BY event_id,kind,source_id,source_version DESC) d;
