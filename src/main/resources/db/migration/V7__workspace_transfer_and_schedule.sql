CREATE TABLE workspace_transfer (
    id bigserial PRIMARY KEY,workspace_id bigint NOT NULL REFERENCES workspace,requested_by bigint NOT NULL REFERENCES app_user,
    recipient bigint NOT NULL REFERENCES app_user,status varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','REVOKED','DECLINED')),
    expires_at timestamptz NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),CHECK(recipient<>requested_by)
);
CREATE UNIQUE INDEX one_workspace_transfer ON workspace_transfer(workspace_id) WHERE status='PENDING';
CREATE TABLE staff_schedule (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,staff_id bigint NOT NULL REFERENCES app_user,
    station_id bigint NOT NULL,starts_at timestamptz NOT NULL,ends_at timestamptz NOT NULL,notes varchar(240),
    assigned_by bigint NOT NULL REFERENCES app_user,CHECK(ends_at>starts_at),
    FOREIGN KEY(event_id,station_id) REFERENCES station(event_id,id)
);
CREATE INDEX staff_schedule_range ON staff_schedule(event_id,staff_id,starts_at,ends_at);
ALTER TABLE wedding ADD COLUMN family_parents varchar(300);
