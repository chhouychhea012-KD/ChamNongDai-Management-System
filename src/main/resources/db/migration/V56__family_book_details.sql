ALTER TABLE historical_gift ADD ceremony_code varchar(40) REFERENCES ceremony_type(code), ADD private_note varchar(500);
CREATE TABLE contact_alias_history (
    id bigserial PRIMARY KEY,workspace_id bigint NOT NULL REFERENCES workspace,alias_id bigint NOT NULL REFERENCES family_contact,
    canonical_id bigint NOT NULL REFERENCES family_contact,action varchar(8) NOT NULL CHECK(action IN ('MERGE','SPLIT')),
    reason varchar(240) NOT NULL,actor_id bigint NOT NULL REFERENCES app_user,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER contact_alias_history_immutable BEFORE UPDATE OR DELETE ON contact_alias_history
FOR EACH ROW EXECUTE FUNCTION deny_mutation();
