CREATE TABLE contact_alias (
    workspace_id bigint NOT NULL,alias_id bigint PRIMARY KEY,canonical_id bigint NOT NULL,
    linked_by bigint NOT NULL REFERENCES app_user,reason varchar(240) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(workspace_id,alias_id) REFERENCES family_contact(workspace_id,id),
    FOREIGN KEY(workspace_id,canonical_id) REFERENCES family_contact(workspace_id,id),CHECK(alias_id<>canonical_id)
);
CREATE TABLE family_import (
    id bigserial PRIMARY KEY,workspace_id bigint NOT NULL REFERENCES workspace,digest char(64) NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user,rows_imported integer NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(workspace_id,digest)
);
CREATE TABLE family_reminder (
    id bigserial PRIMARY KEY,workspace_id bigint NOT NULL,contact_id bigint NOT NULL,owner_id bigint NOT NULL REFERENCES app_user,
    occasion varchar(160) NOT NULL,remind_on date NOT NULL,delivered_at timestamptz,
    FOREIGN KEY(workspace_id,contact_id) REFERENCES family_contact(workspace_id,id)
);
CREATE INDEX due_family_reminder ON family_reminder(remind_on,id) WHERE delivered_at IS NULL;
